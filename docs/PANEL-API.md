# Panel API: how other apps' launches become Betta windows

Status: built in betta-quest PR 94 (PanelHostService), headset-untested. Agreed shape comes from the Lineage thread; this
page is what the Betta side will implement so the framework side can be written
against it.

## Why a bound service

A launch of another app on display 0 has to be answered with "put it on this
virtual display instead", and the answer has to arrive before the launch goes
on. A broadcast has no return value and races with the launch. A socket needs
its own authentication. A bound service gives a reply and uses Android's own
caller checks.

## Interface

Package `io.github.bubbagum88.betta.panelhost`, service
`io.github.bubbagum88.betta/.PanelHostService`, guarded by a caller check: Betta is signed with its own key and system_server
with the platform key, so a signature permission cannot work. The service is
exported, and every call returns -1 / does nothing unless
`Binder.getCallingUid() == 1000`.

```aidl
interface IPanelHost {
    /**
     * An app is about to open on the main display. Returns the id of a
     * virtual display Betta made for it (open it there), or -1: let it open
     * on display 0 as it would have.
     */
    int requestPanel(String pkg, String component, int taskId, int userId);

    /** The framework tells Betta a window's task is gone. */
    void onTaskRemoved(int displayId);
}

interface IPanelHostCallback {
    /** Betta closed the window (its close button), so the task can finish. */
    void onPanelClosed(int displayId);
}
```

`registerCallback(IPanelHostCallback)` on `IPanelHost` lets the framework hear
`onPanelClosed`.

## Answers Betta gives -1 to (open normally)

- Home is not running, or has no free window.
- The app is a VR app (it takes the view itself).
- The component is Betta itself, or the launcher / systemux.
- The caller asks for a window it already has (same task id).

## Betta's side

`requestPanel` makes a window like `HomeRenderer.openAppWindow` does today, but
the app is launched by the framework, not by Betta's root helper, so Betta only
creates the virtual display, the swapchain and the control bar and returns the
display id. Closing a window (control bar) calls `onPanelClosed(displayId)`.

Also -1: the launch is for a user other than 0; the package is Betta, the
lock screen, system UI, the shell or any home app; Betta does not answer within
120 ms (the framework should also time out on its side, about 150 ms, and open
on display 0); or the binder dies.

The framework launches the app itself on the returned display (launch display
id in its activity options). `taskId` is -1 when the task does not exist yet.
A second request for a task that still has an open window returns that
window's display; otherwise it makes a new window.

When Home exits, every window opened for the framework is closed and the
callback's `onPanelClosed(displayId)` is called for each, so the framework ends
those tasks.

## Not yet decided

- Per-app size from the manifest's resize limits (spec 47 section 3).
- A privileged permission in privapp-permissions, for later.
