package io.github.huutien113.extension.zalo.misc;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import java.util.List;

public final class MapsLocationSource extends Binder
{
    private static final String TAG = "HTZaloMapsMicroG";
    private static final String MAP_DELEGATE = "com.google.android.gms.maps.internal.IGoogleMapDelegate";
    private static final String SOURCE = "com.google.android.gms.maps.internal.ILocationSourceDelegate";
    private static final String LISTENER = "com.google.android.gms.maps.internal.IOnLocationChangeListener";
    private static final int SET_LOCATION_SOURCE = 24;
    private static final int ACTIVATE = 1;
    private static final int DEACTIVATE = 2;
    private static final int ON_LOCATION_CHANGED = 2;
    private static final long INTERVAL_MS = 2000L;
    private static final float DISTANCE_M = 5f;
    private static final String[] LAST_KNOWN_PROVIDERS = new String[]
    {
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        "fused",
        LocationManager.PASSIVE_PROVIDER
    };
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Context context;
    private IBinder listener = null;
    private boolean requesting = false;

    private final LocationListener updates = new LocationListener()
    {
        @Override
        public void onLocationChanged(Location location)
        {
            push(location);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras)
        {
        }

        @Override
        public void onProviderEnabled(String provider)
        {
        }

        @Override
        public void onProviderDisabled(String provider)
        {
        }
    };

    private MapsLocationSource(Context context)
    {
        this.context = context;
    }

    public static void install(Object mapDelegate)
    {
        try
        {
            Context context = MapsMicroGHelper.hostContext();
            if (context == null)
            {
                return;
            }
            if ((mapDelegate instanceof IInterface) == false)
            {
                return;
            }
            IBinder map = ((IInterface) mapDelegate).asBinder();
            if (map == null)
            {
                return;
            }
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try
            {
                data.writeInterfaceToken(MAP_DELEGATE);
                data.writeStrongBinder(new MapsLocationSource(context));
                map.transact(SET_LOCATION_SOURCE, data, reply, 0);
                reply.readException();
            }
            finally
            {
                reply.recycle();
                data.recycle();
            }
            Log.i(TAG, "Map location source installed");
        }
        catch (Throwable t)
        {
            Log.w(TAG, "Map location source install failed", t);
        }
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException
    {
        if (code == INTERFACE_TRANSACTION)
        {
            if (reply != null)
            {
                reply.writeString(SOURCE);
            }
            return true;
        }
        if (code != ACTIVATE && code != DEACTIVATE)
        {
            return super.onTransact(code, data, reply, flags);
        }
        data.enforceInterface(SOURCE);
        IBinder activated = null;
        if (code == ACTIVATE)
        {
            activated = data.readStrongBinder();
        }
        synchronized (this)
        {
            this.listener = activated;
        }
        final boolean shouldStart;
        if (activated != null)
        {
            shouldStart = true;
        }
        else
        {
            shouldStart = false;
        }
        MAIN.post(new Runnable()
        {
            @Override
            public void run()
            {
                if (shouldStart == true)
                {
                    start();
                }
                else
                {
                    stop();
                }
            }
        });
        if (reply != null)
        {
            reply.writeNoException();
        }
        return true;
    }

    private void start()
    {
        synchronized (this)
        {
            if (this.listener == null)
            {
                return;
            }
        }
        try
        {
            LocationManager manager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
            if (manager == null)
            {
                return;
            }
            boolean fine = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION);
            boolean coarse = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION);
            if (fine == false && coarse == false)
            {
                return;
            }
            Location last = findLastKnown(manager);
            if (last != null)
            {
                push(last);
            }
            stop();
            List<String> providers = manager.getAllProviders();
            if (fine == true && providers.contains(LocationManager.GPS_PROVIDER) == true)
            {
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVAL_MS, DISTANCE_M, this.updates, Looper.getMainLooper());
                this.requesting = true;
            }
            if (providers.contains(LocationManager.NETWORK_PROVIDER) == true)
            {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, INTERVAL_MS, DISTANCE_M, this.updates, Looper.getMainLooper());
                this.requesting = true;
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private void stop()
    {
        if (this.requesting == false)
        {
            return;
        }
        this.requesting = false;
        try
        {
            LocationManager manager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
            if (manager != null)
            {
                manager.removeUpdates(this.updates);
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private boolean hasPermission(String permission)
    {
        return this.context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static Location findLastKnown(LocationManager manager)
    {
        Location best = null;
        for (int i = 0; i < LAST_KNOWN_PROVIDERS.length; i = i + 1)
        {
            try
            {
                Location loc = manager.getLastKnownLocation(LAST_KNOWN_PROVIDERS[i]);
                if (loc != null)
                {
                    if (best == null || loc.getTime() > best.getTime())
                    {
                        best = loc;
                    }
                }
            }
            catch (SecurityException ignored)
            {
            }
            catch (IllegalArgumentException ignored)
            {
            }
        }
        return best;
    }

    private void push(Location location)
    {
        IBinder target;
        synchronized (this)
        {
            target = this.listener;
        }
        if (target == null || location == null)
        {
            return;
        }
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try
        {
            data.writeInterfaceToken(LISTENER);
            data.writeInt(1);
            location.writeToParcel(data, 0);
            target.transact(ON_LOCATION_CHANGED, data, reply, 0);
            reply.readException();
        }
        catch (Throwable ignored)
        {
        }
        finally
        {
            reply.recycle();
            data.recycle();
        }
    }
}
