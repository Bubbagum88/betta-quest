package android.app;

import android.os.RemoteException;

public interface IActivityManager {
    void registerProcessObserver(IProcessObserver observer) throws RemoteException;
    void unregisterProcessObserver(IProcessObserver observer) throws RemoteException;
}
