package io.github.bubbagum88.questshell;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import android.view.Display;

import io.github.bubbagum88.betta.home.HomeRenderer;

/**
 * The stock shell's 2D display resolver, as the framework sees it (quest1-DECOMP spec 51):
 * before any 2D activity starts, the framework asks which display it goes on. Same action,
 * same interface descriptors, same transaction numbers, so a framework that binds Meta's
 * resolver binds this one. The answer is a display id from Betta Home, or the default display
 * when Home cannot host the app.
 *
 * Only the system may call (everything else is ignored). The wire form is spoken by hand
 * because the framework's own interface classes are not on the compile path.
 */
public final class DisplayResolverService extends Service {
    private static final String TAG = "BettaResolver";
    private static final String RESOLVER = "com.oculus.service.vr2ddisplayresolver.IVr2dDisplayResolverService";
    private static final String CALLBACK = "com.oculus.service.vr2ddisplayresolver.IVr2dDisplayResolverServiceCallback";
    private static final String CANCELLATION = "android.os.ICancellationSignal";
    private static final int SYSTEM_UID = 1000;
    private static final int TX_ON_RESOLVE = IBinder.FIRST_CALL_TRANSACTION;
    private static final int TX_ON_CANCELLABLE = 1, TX_ON_RESULT = 2;
    /** The framework gives a request 5 s; stay well inside it. */
    private static final long BUDGET_MS = 3500;

    private HandlerThread thread;
    private Handler handler;

    /** What the framework calls to cancel a request. */
    private static final class Cancellation extends Binder {
        volatile boolean cancelled;

        Cancellation() { attachInterface(null, CANCELLATION); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == IBinder.FIRST_CALL_TRANSACTION) {      // cancel()
                data.enforceInterface(CANCELLATION);
                cancelled = true;
                if (reply != null) reply.writeNoException();
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }

        @Override public String getInterfaceDescriptor() { return CANCELLATION; }
    }

    private final Binder binder = new Binder() {
        @Override public String getInterfaceDescriptor() { return RESOLVER; }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != TX_ON_RESOLVE) return super.onTransact(code, data, reply, flags);
            if (Binder.getCallingUid() != SYSTEM_UID) {
                Log.w(TAG, "refused a call from uid " + Binder.getCallingUid());
                return true;
            }
            data.enforceInterface(RESOLVER);
            Intent intent = data.readInt() != 0 ? Intent.CREATOR.createFromParcel(data) : null;
            int userId = data.readInt();
            IBinder callback = data.readStrongBinder();
            String id = data.readString();
            handler.post(() -> resolve(intent, userId, callback, id));
            return true;
        }
    };

    private void resolve(Intent intent, int userId, IBinder callback, String id) {
        if (callback == null) return;
        Cancellation signal = new Cancellation();
        if (!call(callback, TX_ON_CANCELLABLE, signal, -1)) return;
        int display = Display.DEFAULT_DISPLAY;
        ComponentName cn = intent != null ? intent.getComponent() : null;
        if (cn != null && userId == 0 && PanelHostService.mayWindow(this, cn.getPackageName())) {
            HomeRenderer home = HomeRenderer.current();
            if (home != null) {
                int made = home.requestFrameworkWindow(cn.getPackageName(), cn.flattenToShortString(), -1, BUDGET_MS);
                if (made >= 0) display = made;
            }
        }
        boolean made = display != Display.DEFAULT_DISPLAY;
        if (signal.cancelled) {                         // nobody wants the answer any more
            if (made) HomeRenderer.current().closeFrameworkWindow(display);
            return;
        }
        Log.i(TAG, "resolve " + (cn != null ? cn.flattenToShortString() : "?") + " (" + id + ") -> display " + display);
        if (!call(callback, TX_ON_RESULT, null, display) && made) {
            HomeRenderer.current().closeFrameworkWindow(display);   // the framework did not take it
        }
    }

    /** One synchronous call on the framework's callback. */
    private static boolean call(IBinder callback, int tx, IBinder token, int displayId) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(CALLBACK);
            if (tx == TX_ON_CANCELLABLE) data.writeStrongBinder(token);
            else data.writeInt(displayId);
            callback.transact(tx, data, reply, 0);
            reply.readException();
            return true;
        } catch (RemoteException | RuntimeException e) {
            Log.w(TAG, "callback " + tx + " failed: " + e);
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        thread = new HandlerThread("BettaResolver");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    @Override public void onDestroy() {
        thread.quitSafely();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return binder; }
}
