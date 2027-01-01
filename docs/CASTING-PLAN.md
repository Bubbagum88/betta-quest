# Casting in Betta — spec and build plan

Status: **plan only, nothing built, nothing headset-tested.** This is the
proposal isaac asked for ("for the rewrite we will want the casting fixed",
2026-12-31) before any casting feature code is written. It covers both targets
Betta runs on — stock Quest OS and Lineage — and splits the work into phases so
the risky parts can be proven one at a time.

**This is gated on the Betta feature freeze.** New Betta features are on hold
until Home is solid (steady 72 fps, working clicks). Casting is a new feature,
so building any phase below waits on isaac lifting that freeze. The plan is here
so it is ready when he does.

## 1. What "casting" actually is (two halves)

Casting is two separable jobs, and almost all of the difficulty is in the second
one:

1. **Signalling** — find the receiver, open a control channel to it, launch its
   receiver app, and negotiate a media session (codecs, keys, resolution).
2. **Media** — capture the VR image, encode it to a video stream (plus audio),
   and transport it to the receiver in real time.

On stock Quest, Meta splits these across two apps (read from the decompiled
`com.oculus.vrcast` in `quest1-DECOMP` / project files
`audits/vrcast-decompiled/`, and from spec 54):

- **`com.oculus.vrcast` does signalling only.** It discovers Chromecast devices
  over mDNS, opens the Cast v2 TLS channel on port 8009, verifies the receiver,
  launches the mirroring receiver app, and runs a localhost HTTP bridge that
  turns Horizon's offer SDP into a Cast OFFER (Opus audio plus H.264 video, or
  VP8 too for `chromecast*` models) and the answer back into SDP (spec 61). It
  also has a Miracast (Wi-Fi Display) adapter and a `MediaProjection` permission
  activity.
- **`com.oculus.horizon` does the media.** vrcast tells Horizon's
  `OVRMediaService` to start casting (`sendStartCastMwsIntent(w, h, fps)`);
  Horizon captures the compositor eye buffer, encodes it with MediaCodec, runs
  the actual WebRTC transport in `liboculus_p2p.so`, and posts its offer SDP to
  vrcast's local bridge. The frames never pass through vrcast.

**Consequence for Betta:** the signalling half is pure Java and fully
decompiled, so it is clean-room-specifiable and tractable. The media half is the
hard, new work, and on Lineage there is no Horizon to borrow it from.

## 2. Where we are today

- **Stock Quest OS, Meta account signed in:** casting already works through
  Horizon + vrcast. The only real defect is lag to a **dual-homed receiver** (a
  TV with Ethernet *and* Wi-Fi both live): the TV sends RTCP feedback from its
  other IP, Horizon's old WebRTC drops it as "non-STUN packet from unknown
  address", bitrate estimation stalls, and it falls to ~2 fps. We shipped a
  QuestEnhancer Zygisk shim (cast feedback shim v6) that rewrites those packet
  sources; isaac confirmed it casts well on both his TVs (2026-12-12). Capture
  topped out near 24 fps on this hardware.
- **Stock on Lineage (Meta apps, image 31):** casting gives a black screen and
  no audio. Not the RTCP bug — Horizon refuses to start its encoder because its
  Platform context has no signed-in Meta user
  (`ovr_Livestream_InitializeForCastingNativeReceiver` fails, "No packagename
  set"). We will **not** forge Meta credentials. So on Lineage, leaning on
  Horizon is a dead end; Betta must do its own capture and streaming.
- **Betta today:** the Sharing panel (`docs/SHARING.md`) has a **Cast** tile,
  but it reads *"No capture service on this headset yet."* Photo/Video already
  work on Lineage via a root screen grab (`screencap` / `screenrecord` through
  the root helper), but what they save is the raw scanned-out framebuffer: both
  eyes side by side, lens-warped, possibly upside down. That is the capture
  problem in miniature — functional bytes, wrong picture for a viewer.

## 3. The two build targets

### 3a. Stock Quest OS (Betta as priv-app, Horizon present)

Here Betta does **not** need its own media engine. It should drive the existing,
working pipeline:

- **Cast tile → Horizon intents** exactly as spec 54 documents: `startService`
  to `com.oculus.horizon/.service_media.OVRMediaService` with `message_type`
  `VRCAST_START_FROM_AUI` + `deviceid` (TV), or `START_LOCAL_STREAM` (+
  `cast_option_www` for browser); `STOP_LOCAL_STREAM` to stop.
- **Device list + cast state:** reuse vrcast's device list, and bind Metacam's
  `CastingService` for the on/off state (spec 54 §2, V2 listener).
- **The lag fix** ships as an **optional bundled module** (the cast feedback
  shim we already have), not core Betta.
- **Open risk (headset check):** the `_ci_` trusted-caller parcelable on those
  intents (spec 54, headset check 1). Betta is not Meta-signed, so Horizon may
  reject the call. If it does, the stock path needs either a system-hook shim or
  falling back to the Lineage-style self-capture path below. **This single test
  decides whether the stock path is cheap or expensive — run it first.**

### 3b. Lineage (no Horizon, no Meta account) — the real work

Betta owns both halves. Broken into capture, encode, transport, audio.

**Capture (the hard part).** Options, worst to best:
- *screenrecord / MediaProjection* — what Sharing uses now. Gives the warped
  side-by-side buffer. Usable as a Phase-0 fallback; ugly on a TV.
- **Monado mirror blit (recommended source).** On Lineage the VR image is
  composited by Monado (`monado-quest1`). Monado can present a flat mirror of
  one eye; wiring that mirror to an encoder input surface gives a **clean,
  single-eye, correctly-oriented** frame without going through the warped
  framebuffer. This is the right long-term capture and it is ours to change.
  It needs a small Monado addition (a mirror → `ANativeWindow`/`Surface` output)
  — track it in `monado-quest1`, not here.

**Encode.** `MediaCodec` hardware encoder (Adreno 540 / OMX AVC). H.264 is
universal on receivers; Cast mirroring also accepts VP8. Feed it the capture
Surface directly (surface-input, no CPU copy). Known ceiling from stock: ~24 fps
and a few Mbit/s on this hardware — design for that, not 60 fps.

**Transport.** Depends on the receiver (section 4). For Google Cast, the media
format on the wire is **not yet known**: it is in Horizon's native library, which
has not been read (spec 61, "Open"). Settle that before choosing a library. The
signalling half is fully specified in spec 61.

**Audio.** Lineage is Android 10, so `AudioPlaybackCapture` (API 29) is
available; with root we can capture the system/app mix even where an app opts
out, or use a `REMOTE_SUBMIX` `AudioRecord`. Encode Opus (Cast mirroring) or AAC
(RTSP). Mux/sync against the video timestamps. Stock Horizon mixes game audio
into the cast; we must match that or casting is silent.

## 4. Which receivers first

isaac's receivers are Chromecast-built-in TVs (the Vizio, and a newer TV), so
**Google Cast mirroring is the end goal.** But it is the hardest transport, so
de-risk the pipeline first against an easier receiver:

- **Phase 0 — document what exists.** The warped `screenrecord` grab, viewable
  by pulling the file or via `scrcpy` to a PC. Already in Betta; just label it.
- **Phase 1 — clean capture to a PC over RTSP/RTP.** Monado single-eye mirror →
  MediaCodec H.264 → a tiny RTSP server in Betta. Receiver: VLC / ffplay on any
  PC. This proves capture + encode + real-time network **without** the Cast
  WebRTC handshake. Lowest-risk first win, and useful on its own (PC viewing /
  recording, which the community already asks for).
- **Phase 2 — Google Cast mirroring to the TVs.** First settle the wire format
  (read `liboculus_p2p.so` or capture a working cast), then add the signalling
  from spec 61 and a sender carrying H.264 video and Opus audio. Because we own
  the sender, **accept feedback from a dual-homed receiver's second address by
  design** instead of shimming Horizon. Receivers: the two TVs.
- **Phase 3 — optional Miracast/Wi-Fi Display.** Only if a reporter has a
  receiver the Cast path can't reach. The Qualcomm WFD stack is decompiled in
  vrcast; still high-effort. Park unless asked.

## 5. Clean-room order (spec before code)

Per Betta's rule, feature code comes from a behaviour spec in `quest1-DECOMP`,
not from the decompile. Spec 54 covers the trigger IPC and **spec 61** covers
VrCast's discovery, control channel and media offer. A further spec is needed
for the media transport before Phase 2. Phase 1 (plain RTSP/RTP) needs none.

## 6. What must be proven on a headset (isaac runs every device action)

In rough order of what gates the plan:

1. **Stock `_ci_` check** (§3a): does Horizon accept a cast-start intent from a
   non-Meta-signed Betta priv-app? Decides the whole stock path's cost.
2. **Monado mirror capture** (§3b): can Monado present a single clean eye to an
   encoder Surface, right-side-up? Orientation and warp are the known traps.
3. **MediaCodec on Adreno 540:** real encoder fps / bitrate ceiling with
   surface input while Home holds 72 fps (CPU/GPU budget).
4. **Phase-1 RTSP** end to end to a PC (latency, stability over minutes).
5. **Phase-2 Cast handshake** to each TV, and the dual-homed RTCP behaviour with
   our own sender.
6. **Audio capture** path on Lineage (`AudioPlaybackCapture` vs root submix) and
   A/V sync.

None of these have been tried. Automated/unit tests (path building, protocol
message framing, SDP munging) can and should run on a PC first; the capture,
encoder-rate, network and A/V-sync facts can only come from the headset.

## 7. Recommendation (one line)

When the freeze lifts: build **Phase 1 (clean single-eye capture
to a PC over RTSP)** first to prove the capture+encode pipeline cheaply, run
headset checks 1–4, spec the Cast media transport, then build **Phase 2 (Google Cast to the TVs)** with the
RTCP fix designed in from the start. Keep the stock path as a thin wrapper over
Horizon's existing (working) pipeline, pending the `_ci_` test.
