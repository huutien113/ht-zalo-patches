package io.github.huutien113.extension.zalo.misc;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AccountManagerCallback;
import android.accounts.AccountManagerFuture;
import android.accounts.AuthenticatorDescription;
import android.accounts.OperationCanceledException;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.os.UserHandle;
import android.text.TextUtils;
import android.util.Log;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.huutien113.extension.zalo.ZaloSignatureBypass;
import io.github.huutien113.extension.zalo.ZaloStrings;
import io.github.huutien113.extension.zalo.settings.ActivityResultBridge;

public final class MicroGHelper {
    private static final String LOG_TAG = "HTZaloPatches";
    public static final String PACKAGE = "app.revanced.android.gms";
    public static final String ACCOUNT_TYPE = "app.revanced";
    public static final String GOOGLE_ACCOUNT_TYPE = "com.google";
    public static final String GOOGLE_GMS_PACKAGE = "com.google.android.gms";
    public static final String ACCOUNTS_PERMISSION = "android.permission.GET_ACCOUNTS";
    private static final String DOWNLOAD_URL = "https://morphe.software/microg";
    private static final String LEGACY_ACCOUNT_EXTRA = "authAccount";
    private static final int ACCOUNT_PICKER_REQUEST_CODE = 0x3eb;
    private static final int REQUEST_ACCOUNTS_PERMISSION = 0x676767;
    private static final int MAX_ACCOUNTS_PERMISSION_ATTEMPTS = 5;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean LAUNCHER_PROMPT_SHOWN = new AtomicBoolean(false);
    private static final AtomicBoolean HANDLER_REGISTERED = new AtomicBoolean(false);
    private static final AtomicInteger REQ_ACCOUNTS_PERM_ATTEMPTS = new AtomicInteger(0);
    private static final ThreadLocal<Activity> PENDING_LAUNCHER_ACTIVITY = new ThreadLocal<Activity>();
    private static final ThreadLocal<Object> PENDING_SYNC_VIEW = new ThreadLocal<Object>();
    private static final ThreadLocal<Integer> PENDING_SYNC_REQ = new ThreadLocal<Integer>();
    private static final ThreadLocal<Integer> PENDING_SYNC_RES = new ThreadLocal<Integer>();
    private static final ThreadLocal<Intent> PENDING_SYNC_DATA = new ThreadLocal<Intent>();

    private static volatile boolean requestingAccountsPerm = false;
    private static volatile WeakReference<Object> accountListInst = new WeakReference<Object>(null);
    private static volatile String accountListSelection;
    private static volatile String accountListMethodName;
    private static volatile String driveRefreshMethodName;

    private MicroGHelper() {
    }

    private static void ensurePermissionHandlerRegistered() {
        if (HANDLER_REGISTERED.compareAndSet(false, true) == false) {
            return;
        }
        ActivityResultBridge.registerPermissionResultHandler(new ActivityResultBridge.PermissionResultHandler() {
            @Override
            public boolean onRequestPermissionsResult(Activity activity, int requestCode, String[] permissions, int[] grantResults) {
                if (requestCode == REQUEST_ACCOUNTS_PERMISSION) {
                    onAccountsPermResult(activity);
                    return true;
                }
                return false;
            }
        });
    }

    public static void onLauncherCreatedEnter(Activity activity) {
        PENDING_LAUNCHER_ACTIVITY.set(activity);
    }

    public static void onLauncherCreatedExit() {
        Activity activity = PENDING_LAUNCHER_ACTIVITY.get();
        PENDING_LAUNCHER_ACTIVITY.remove();
        if (activity != null) {
            onLauncherCreated(activity);
        }
    }

    public static void onLauncherCreated(Activity activity) {
        ensurePermissionHandlerRegistered();
        if (activity == null) {
            return;
        }
        if (LAUNCHER_PROMPT_SHOWN.compareAndSet(false, true) == true) {
            checkGmsCore(activity);
        }
    }

    public static Context resolveContext(Context preferred) {
        if (preferred != null) {
            return preferred;
        }
        Activity current = ActivityResultBridge.getCurrentActivity();
        if (current != null) {
            return current;
        }
        return ZaloSignatureBypass.getAppContext();
    }

    public static boolean isMicroGInstalled(Context context) {
        Context resolved = resolveContext(context);
        if (resolved == null) {
            return false;
        }
        try {
            PackageInfo info = resolved.getPackageManager().getPackageInfo(PACKAGE, 0);
            if (info != null && info.applicationInfo != null && info.applicationInfo.enabled == true) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            AccountManager accountManager = AccountManager.get(resolved);
            AuthenticatorDescription[] descriptions = accountManager.getAuthenticatorTypes();
            if (descriptions != null) {
                for (int i = 0; i < descriptions.length; i++) {
                    AuthenticatorDescription description = descriptions[i];
                    if (description != null && PACKAGE.equals(description.packageName) == true) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean hasGetAccountsPermission(Context context) {
        Context resolved = resolveContext(context);
        if (resolved == null) {
            return false;
        }
        try {
            int state = resolved.checkSelfPermission(ACCOUNTS_PERMISSION);
            if (state == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    public static Account[] queryAccountsFromMicroG(Context context) {
        Context resolved = resolveContext(context);
        if (resolved == null) {
            return null;
        }
        try {
            Uri uri = Uri.parse("content://" + PACKAGE + ".auth.accounts");
            Bundle result = resolved.getContentResolver().call(uri, "get_accounts", ACCOUNT_TYPE, null);
            if (result == null) {
                return null;
            }
            Parcelable[] parcelables = result.getParcelableArray("accounts");
            if (parcelables == null) {
                return new Account[0];
            }
            List<Account> accounts = new ArrayList<Account>(parcelables.length);
            for (int i = 0; i < parcelables.length; i++) {
                Parcelable item = parcelables[i];
                if (item instanceof Account) {
                    accounts.add((Account) item);
                }
            }
            return accounts.toArray(new Account[0]);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "MicroG queryAccountsFromMicroG failed", t);
        }
        return null;
    }

    public static Context findContext(Object instance) {
        if (instance instanceof Context) {
            return (Context) instance;
        }
        if (instance == null) {
            return null;
        }
        Class<?> clazz = instance.getClass();
        while (clazz != null && clazz != Object.class) {
            Field[] fields = clazz.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                Field field = fields[i];
                if (Context.class.isAssignableFrom(field.getType()) == false) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(instance);
                    if (value instanceof Context) {
                        return (Context) value;
                    }
                } catch (Throwable ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return findViewControllerContext(instance);
    }

    private static Context findViewControllerContext(Object instance) {
        try {
            Method getContextMethod = instance.getClass().getMethod("getContext");
            Object result = getContextMethod.invoke(instance);
            if (result instanceof Context) {
                return (Context) result;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (current instanceof Activity) {
                return (Activity) current;
            }
            if ((current instanceof ContextWrapper) == false) {
                break;
            }
            Context base = ((ContextWrapper) current).getBaseContext();
            if (base == current) {
                break;
            }
            current = base;
        }
        return ActivityResultBridge.getCurrentActivity();
    }

    public static boolean checkGmsCore(final Activity activity) {
        if (activity == null) {
            return true;
        }
        if (isMicroGInstalled(activity) == true) {
            return true;
        }
        if (activity.isFinishing() == false && activity.isDestroyed() == false) {
            try {
                boolean english = ZaloStrings.isEnglish(activity);
                String title;
                String message;
                String cancelText;
                String installText;
                if (english == true) {
                    title = "microG required";
                    message = "Google Drive backup and restore needs microG-RE.";
                    cancelText = "Cancel";
                    installText = "Install";
                } else {
                    title = "Cần microG";
                    message = "Sao lưu và phục hồi Google Drive cần microG-RE.";
                    cancelText = "Hủy";
                    installText = "Cài đặt";
                }

                AlertDialog.Builder builder = new AlertDialog.Builder(activity);
                builder.setTitle(title);
                builder.setMessage(message);
                builder.setNegativeButton(cancelText, null);
                builder.setPositiveButton(installText, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            Intent viewIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_URL));
                            activity.startActivity(viewIntent);
                        } catch (ActivityNotFoundException ignored) {
                        } catch (RuntimeException ignored) {
                        }
                    }
                });
                builder.show();
            } catch (RuntimeException ignored) {
            }
        }
        return false;
    }

    public static Account[] getAccountsByType(AccountManager accountManager, String type) {
        ensurePermissionHandlerRegistered();
        if (accountManager == null) {
            return new Account[0];
        }
        if (GOOGLE_ACCOUNT_TYPE.equals(type) == false) {
            return accountManager.getAccountsByType(type);
        }
        Context ctx = resolveContext(null);
        if (isMicroGInstalled(ctx) == false) {
            return accountManager.getAccountsByType(type);
        }
        Account[] result = accountManager.getAccountsByType(ACCOUNT_TYPE);
        if (result != null && result.length > 0) {
            return result;
        }
        Account[] fromMicroG = queryAccountsFromMicroG(ctx);
        if (fromMicroG != null && fromMicroG.length > 0) {
            return fromMicroG;
        }
        if (hasGetAccountsPermission(ctx) == false) {
            requestAccountsPerm(ctx, ActivityResultBridge.getCurrentActivity());
        }
        if (result != null) {
            return result;
        }
        return new Account[0];
    }

    public static Account[] getAccountsByTypeForPackage(AccountManager accountManager, String type, String packageName) {
        ensurePermissionHandlerRegistered();
        if (accountManager == null) {
            return new Account[0];
        }
        if (GOOGLE_ACCOUNT_TYPE.equals(type) == false) {
            return accountManager.getAccountsByTypeForPackage(type, packageName);
        }
        Context ctx = resolveContext(null);
        if (isMicroGInstalled(ctx) == false) {
            return accountManager.getAccountsByTypeForPackage(type, packageName);
        }
        Account[] result = accountManager.getAccountsByTypeForPackage(ACCOUNT_TYPE, packageName);
        if (result != null && result.length > 0) {
            return result;
        }
        Account[] fromMicroG = queryAccountsFromMicroG(ctx);
        if (fromMicroG != null && fromMicroG.length > 0) {
            return fromMicroG;
        }
        if (hasGetAccountsPermission(ctx) == false) {
            requestAccountsPerm(ctx, ActivityResultBridge.getCurrentActivity());
        }
        if (result != null) {
            return result;
        }
        return new Account[0];
    }

    public static AccountManagerFuture<Bundle> addAccount(
        AccountManager accountManager,
        String accountType,
        String authTokenType,
        String[] requiredFeatures,
        Bundle addAccountOptions,
        Activity activity,
        final AccountManagerCallback<Bundle> callback,
        Handler handler
    ) {
        ensurePermissionHandlerRegistered();
        if (GOOGLE_ACCOUNT_TYPE.equals(accountType) == false) {
            return accountManager.addAccount(accountType, authTokenType, requiredFeatures, addAccountOptions, activity, callback, handler);
        }
        Context ctx = resolveContext(activity);
        if (isMicroGInstalled(ctx) == false) {
            return accountManager.addAccount(accountType, authTokenType, requiredFeatures, addAccountOptions, activity, callback, handler);
        }

        String requested = "";
        if (addAccountOptions != null) {
            String value = addAccountOptions.getString(LEGACY_ACCOUNT_EXTRA);
            if (value != null) {
                requested = value;
            }
        }

        if (hasGetAccountsPermission(ctx) == false && requestAccountsPerm(ctx, activity) == true) {
            final Bundle empty = new Bundle();
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    if (callback != null) {
                        callback.run(new FinishedAccountManagerFuture(empty));
                    }
                }
            });
            return new FinishedAccountManagerFuture(empty);
        }

        if (TextUtils.isEmpty(requested) == false) {
            Account[] existing = queryAccountsFromMicroG(ctx);
            if (existing != null && existing.length > 0) {
                String selected = null;
                for (int i = 0; i < existing.length; i++) {
                    Account account = existing[i];
                    if (account != null && requested.equalsIgnoreCase(account.name) == true) {
                        selected = account.name;
                        break;
                    }
                }
                if (selected != null) {
                    final Bundle result = new Bundle();
                    result.putString(AccountManager.KEY_ACCOUNT_NAME, selected);
                    result.putString(LEGACY_ACCOUNT_EXTRA, selected);
                    result.putString(AccountManager.KEY_ACCOUNT_TYPE, GOOGLE_ACCOUNT_TYPE);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (callback != null) {
                                callback.run(new FinishedAccountManagerFuture(result));
                            }
                        }
                    });
                    return new FinishedAccountManagerFuture(result);
                }
            }
        }

        AccountManagerCallback<Bundle> wrappedCallback = new AccountManagerCallback<Bundle>() {
            @Override
            public void run(AccountManagerFuture<Bundle> future) {
                try {
                    Bundle bundle = future.getResult();
                    if (bundle != null) {
                        String name = bundle.getString(AccountManager.KEY_ACCOUNT_NAME);
                        if (TextUtils.isEmpty(name) == true) {
                            name = bundle.getString(LEGACY_ACCOUNT_EXTRA);
                        }
                        if (TextUtils.isEmpty(name) == false) {
                            bundle.putString(LEGACY_ACCOUNT_EXTRA, name);
                            bundle.putString(AccountManager.KEY_ACCOUNT_TYPE, GOOGLE_ACCOUNT_TYPE);
                        }
                    }
                } catch (OperationCanceledException ignored) {
                } catch (Throwable ignored) {
                }
                if (callback != null) {
                    callback.run(future);
                }
            }
        };

        return accountManager.addAccount(ACCOUNT_TYPE, authTokenType, requiredFeatures, addAccountOptions, activity, wrappedCallback, handler);
    }

    public static void invalidateAuthToken(AccountManager accountManager, String accountType, String authToken) {
        if (accountManager == null || authToken == null) {
            return;
        }
        String targetType = accountType;
        if (GOOGLE_ACCOUNT_TYPE.equals(accountType) == true && isMicroGInstalled(null) == true) {
            targetType = ACCOUNT_TYPE;
        }
        accountManager.invalidateAuthToken(targetType, authToken);
    }

    private static Bundle requestMicroGToken(Context context, Account microgAccount, String scope) throws Exception {
        AccountManager am = AccountManager.get(context);
        AccountManagerFuture<Bundle> future = am.getAuthToken(microgAccount, scope, null, false, null, null);
        return future.getResult(15L, TimeUnit.SECONDS);
    }

    @SuppressWarnings("deprecation")
    public static String getToken(Context context, Account account, String scope, Bundle extras) throws IOException {
        if (context == null || account == null || scope == null) {
            return null;
        }
        boolean isGoogle = GOOGLE_ACCOUNT_TYPE.equals(account.type);
        boolean isMicroG = ACCOUNT_TYPE.equals(account.type);
        if (isGoogle == false && isMicroG == false) {
            return null;
        }
        if (isMicroGInstalled(context) == false) {
            return null;
        }
        Account microgAccount = new Account(account.name, ACCOUNT_TYPE);
        try {
            Bundle result = null;
            Throwable firstFailure = null;
            try {
                result = requestMicroGToken(context, microgAccount, scope);
            } catch (Throwable t) {
                firstFailure = t;
            }
            boolean isTimeoutFailure = false;
            if (firstFailure != null && (firstFailure instanceof OperationCanceledException) == true) {
                isTimeoutFailure = true;
            }
            boolean needsTrimRetry = scope.startsWith("oauth2: ") == true && isTimeoutFailure == false;
            if (needsTrimRetry == true) {
                boolean hasToken = false;
                boolean hasIntent = false;
                if (result != null) {
                    String maybeToken = result.getString(AccountManager.KEY_AUTHTOKEN);
                    if (maybeToken != null && maybeToken.isEmpty() == false) {
                        hasToken = true;
                    }
                    if (result.getParcelable(AccountManager.KEY_INTENT) != null) {
                        hasIntent = true;
                    }
                }
                if (hasToken == false && hasIntent == false) {
                    String trimmedScope = "oauth2:" + scope.substring(7).trim();
                    Log.i(LOG_TAG, "MicroG retrying getToken with trimmed scope");
                    try {
                        result = requestMicroGToken(context, microgAccount, trimmedScope);
                        firstFailure = null;
                    } catch (Throwable t2) {
                        if (firstFailure == null) {
                            firstFailure = t2;
                        }
                    }
                }
            }
            if (firstFailure != null) {
                throw firstFailure;
            }
            if (result != null) {
                String token = result.getString(AccountManager.KEY_AUTHTOKEN);
                if (token != null && token.isEmpty() == false) {
                    Log.i(LOG_TAG, "MicroG token acquired");
                    return token;
                }
                Intent recoveryIntent = result.getParcelable(AccountManager.KEY_INTENT);
                if (recoveryIntent != null) {
                    Log.i(LOG_TAG, "MicroG returned recovery intent");
                    Throwable recoveryException = buildUserRecoverableException(context.getClassLoader(), recoveryIntent);
                    if (recoveryException != null) {
                        sneakyThrow(recoveryException);
                    }
                }
            }
        } catch (Throwable t) {
            if ("com.google.android.gms.auth.UserRecoverableAuthException".equals(t.getClass().getName()) == true) {
                sneakyThrow(t);
            }
            Log.e(LOG_TAG, "MicroG getToken failed for scope=" + scope, t);
            if (t instanceof IOException) {
                throw (IOException) t;
            }
            throw new IOException("MicroG GoogleAuthUtil failed", t);
        }
        Log.e(LOG_TAG, "MicroG getToken returned empty result for scope=" + scope);
        throw new IOException("MicroG GoogleAuthUtil returned no token");
    }

    public static boolean clearToken(Context context, String token) {
        if (context == null || token == null) {
            return false;
        }
        if (isMicroGInstalled(context) == false) {
            return false;
        }
        try {
            AccountManager.get(context).invalidateAuthToken(ACCOUNT_TYPE, token);
        } catch (Throwable t) {
            Log.e(LOG_TAG, "MicroG clearToken failed", t);
        }
        return true;
    }

    private static Throwable buildUserRecoverableException(ClassLoader classLoader, Intent intent) {
        try {
            ClassLoader loader = classLoader;
            if (loader == null) {
                loader = MicroGHelper.class.getClassLoader();
            }
            Class<?> exClass = Class.forName("com.google.android.gms.auth.UserRecoverableAuthException", false, loader);
            Constructor<?> ctor = exClass.getConstructor(Intent.class, String.class);
            Object instance = ctor.newInstance(intent, "NeedPermission");
            if (instance instanceof Throwable) {
                return (Throwable) instance;
            }
        } catch (Throwable t) {
            Log.e(LOG_TAG, "MicroG buildUserRecoverableException failed", t);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable t) throws T {
        throw (T) t;
    }

    public static boolean bindService(Context context, Intent intent, ServiceConnection conn, int flags) {
        return context.bindService(remapGooglePackage(context, intent), conn, flags);
    }

    public static boolean bindService(Context context, Intent intent, int flags, Executor executor, ServiceConnection conn) {
        Intent remapped = remapGooglePackage(context, intent);
        if (Build.VERSION.SDK_INT >= 29) {
            return context.bindService(remapped, flags, executor, conn);
        }
        return context.bindService(remapped, conn, flags);
    }

    public static boolean bindServiceAsUser(Context context, Intent intent, ServiceConnection conn, int flags, UserHandle user) {
        Intent remapped = remapGooglePackage(context, intent);
        try {
            Method m = Context.class.getMethod("bindServiceAsUser", Intent.class, ServiceConnection.class, int.class, UserHandle.class);
            Object result = m.invoke(context, remapped, conn, flags, user);
            if (result instanceof Boolean) {
                return ((Boolean) result).booleanValue();
            }
        } catch (Throwable ignored) {
        }
        return context.bindService(remapped, conn, flags);
    }

    public static ComponentName startService(Context context, Intent intent) {
        return context.startService(remapGooglePackage(context, intent));
    }

    public static void startActivity(Context context, Intent intent) {
        context.startActivity(remapAccountPicker(context, intent));
    }

    public static void startActivityForResult(Activity activity, Intent intent, int requestCode) {
        activity.startActivityForResult(remapAccountPicker(activity, intent), requestCode);
    }

    public static Intent remapGooglePackage(Context context, Intent source) {
        if (source == null || isMicroGInstalled(context) == false) {
            return source;
        }
        Intent copy = null;
        ComponentName component = source.getComponent();
        if (component != null && GOOGLE_GMS_PACKAGE.equals(component.getPackageName()) == true) {
            copy = new Intent(source);
            copy.setComponent(new ComponentName(PACKAGE, component.getClassName()));
        }
        if (GOOGLE_GMS_PACKAGE.equals(source.getPackage()) == true) {
            if (copy == null) {
                copy = new Intent(source);
            }
            copy.setPackage(PACKAGE);
        }
        String action = source.getAction();
        if (action != null && action.startsWith("com.google.android.gms.") == true) {
            if (copy == null) {
                copy = new Intent(source);
            }
            copy.setAction(PACKAGE + action.substring(GOOGLE_GMS_PACKAGE.length()));
        }
        if (copy != null) {
            return copy;
        }
        return source;
    }

    public static Intent remapAccountPicker(Context context, Intent source) {
        if (source == null || isMicroGInstalled(context) == false) {
            return source;
        }
        if (source.hasExtra("accountTypes") == false
            && source.hasExtra(AccountManager.KEY_ACCOUNT_TYPE) == false) {
            return source;
        }
        Intent copy = new Intent(source);
        String[] types = copy.getStringArrayExtra("accountTypes");
        if (types != null && types.length > 0) {
            for (int i = 0; i < types.length; i++) {
                if (GOOGLE_ACCOUNT_TYPE.equals(types[i]) == true) {
                    copy.putExtra("accountTypes", new String[] { ACCOUNT_TYPE });
                    break;
                }
            }
        }
        if (GOOGLE_ACCOUNT_TYPE.equals(copy.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE)) == true) {
            copy.putExtra(AccountManager.KEY_ACCOUNT_TYPE, ACCOUNT_TYPE);
        }
        return copy;
    }

    public static boolean tryOpenDriveAccountPicker(Object view) {
        Activity activity = findActivity(findContext(view));
        if (activity == null) {
            return false;
        }
        try {
            if (checkGmsCore(activity) == false) {
                return true;
            }
            Intent picker = AccountManager.newChooseAccountIntent(
                null, null, new String[] { ACCOUNT_TYPE },
                null, null, null, null
            );
            if (picker == null) {
                return false;
            }
            activity.startActivityForResult(picker, ACCOUNT_PICKER_REQUEST_CODE);
            return true;
        } catch (ActivityNotFoundException t) {
            Log.e(LOG_TAG, "MicroG tryOpenDriveAccountPicker no activity", t);
            return false;
        } catch (Throwable t) {
            Log.e(LOG_TAG, "MicroG tryOpenDriveAccountPicker failed", t);
            return false;
        }
    }

    public static Intent prepareAndTrackAccountActivityResult(Object view, int requestCode, int resultCode, Intent data) {
        Intent prepared = prepareAccountActivityResult(requestCode, resultCode, data);
        PENDING_SYNC_VIEW.set(view);
        PENDING_SYNC_REQ.set(Integer.valueOf(requestCode));
        PENDING_SYNC_RES.set(Integer.valueOf(resultCode));
        PENDING_SYNC_DATA.set(prepared);
        return prepared;
    }

    public static void scheduleAccountRefreshExit() {
        PENDING_SYNC_VIEW.remove();
        PENDING_SYNC_REQ.remove();
        PENDING_SYNC_RES.remove();
        PENDING_SYNC_DATA.remove();
    }

    public static Intent prepareAccountActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != ACCOUNT_PICKER_REQUEST_CODE || resultCode != Activity.RESULT_OK || data == null) {
            return data;
        }
        String accountName = extractAccountName(data);
        if (accountName == null) {
            return data;
        }
        Intent copy = new Intent(data);
        copy.putExtra(LEGACY_ACCOUNT_EXTRA, accountName);
        return copy;
    }

    public static void setDriveRefreshMethodName(String methodName) {
        if (methodName != null && methodName.isEmpty() == false) {
            driveRefreshMethodName = methodName;
        }
    }

    public static void scheduleAccountRefresh(Object view, int requestCode, int resultCode, Intent data) {
        scheduleAccountRefresh(view, requestCode, resultCode, data, driveRefreshMethodName);
    }

    public static void scheduleAccountRefresh(Object view, int requestCode, int resultCode, Intent data, final String refreshMethodName) {
        if (view == null || requestCode != ACCOUNT_PICKER_REQUEST_CODE || resultCode != Activity.RESULT_OK || data == null) {
            return;
        }
        final String accountName = extractAccountName(data);
        if (accountName == null || accountName.isEmpty() == true) {
            return;
        }
        final WeakReference<Object> reference = new WeakReference<Object>(view);
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                Object target = reference.get();
                if (target == null) {
                    return;
                }
                try {
                    Method refresh = findStringMethod(target.getClass(), refreshMethodName);
                    if (refresh != null) {
                        refresh.setAccessible(true);
                        refresh.invoke(target, accountName);
                    }
                } catch (Throwable ignored) {
                }
            }
        }, 250L);
    }

    private static String extractAccountName(Intent data) {
        if (data == null) {
            return null;
        }
        try {
            String name = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
            if (name == null || name.isEmpty() == true) {
                name = data.getStringExtra(LEGACY_ACCOUNT_EXTRA);
            }
            if (name == null || name.isEmpty() == true) {
                return null;
            }
            return name;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method findStringMethod(Class<?> targetClass, String preferredName) {
        if (preferredName != null && preferredName.isEmpty() == false) {
            Class<?> current = targetClass;
            while (current != null && current != Object.class) {
                try {
                    return current.getDeclaredMethod(preferredName, String.class);
                } catch (NoSuchMethodException ignored) {
                    current = current.getSuperclass();
                }
            }
        }
        String[] candidates = new String[] { "R6", "P6", "A6" };
        for (int i = 0; i < candidates.length; i++) {
            try {
                return targetClass.getMethod(candidates[i], String.class);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    public static void setAccountListMethodName(String methodName) {
        if (methodName != null && methodName.isEmpty() == false) {
            accountListMethodName = methodName;
        }
    }

    public static void recordAccountListView(Object view, String selection) {
        ensurePermissionHandlerRegistered();
        if (view != null) {
            accountListInst = new WeakReference<Object>(view);
            accountListSelection = selection;
        }
    }

    public static void recordAccountListView(Object view, String selection, String invalidateMethodName) {
        ensurePermissionHandlerRegistered();
        if (view != null) {
            accountListInst = new WeakReference<Object>(view);
            accountListSelection = selection;
            accountListMethodName = invalidateMethodName;
        }
    }

    private static boolean requestAccountsPerm(Context context, Activity activity) {
        ensurePermissionHandlerRegistered();
        if (requestingAccountsPerm == true) {
            return true;
        }
        if (REQ_ACCOUNTS_PERM_ATTEMPTS.get() >= MAX_ACCOUNTS_PERMISSION_ATTEMPTS) {
            return false;
        }
        Activity targetActivity = activity;
        if (targetActivity == null && context instanceof Activity) {
            targetActivity = (Activity) context;
        }
        if (targetActivity == null) {
            targetActivity = ActivityResultBridge.getCurrentActivity();
        }
        if (targetActivity == null || targetActivity.isFinishing() == true || targetActivity.isDestroyed() == true) {
            return false;
        }
        requestingAccountsPerm = true;
        REQ_ACCOUNTS_PERM_ATTEMPTS.incrementAndGet();
        final Activity target = targetActivity;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    target.requestPermissions(new String[] { ACCOUNTS_PERMISSION }, REQUEST_ACCOUNTS_PERMISSION);
                    MAIN.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            requestingAccountsPerm = false;
                        }
                    }, 10000L);
                } catch (Throwable t) {
                    requestingAccountsPerm = false;
                }
            }
        });
        return true;
    }

    private static void onAccountsPermResult(Context context) {
        requestingAccountsPerm = false;
        Context resolved = resolveContext(context);
        if (resolved == null) {
            return;
        }
        if (hasGetAccountsPermission(resolved) == false) {
            return;
        }
        REQ_ACCOUNTS_PERM_ATTEMPTS.set(0);
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                refreshAccountList();
            }
        }, 400L);
    }

    private static void refreshAccountList() {
        Object inst = accountListInst.get();
        String methodName = accountListMethodName;
        if (inst == null || methodName == null || methodName.isEmpty() == true) {
            return;
        }
        try {
            Method refresher = findStringMethod(inst.getClass(), methodName);
            if (refresher != null) {
                refresher.setAccessible(true);
                refresher.invoke(inst, accountListSelection);
            }
        } catch (Throwable ignored) {
        }
    }

    public static final class FinishedAccountManagerFuture implements AccountManagerFuture<Bundle> {
        private final Bundle result;

        public FinishedAccountManagerFuture(Bundle result) {
            this.result = result;
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            return false;
        }

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public boolean isDone() {
            return true;
        }

        @Override
        public Bundle getResult() {
            return result;
        }

        @Override
        public Bundle getResult(long timeout, TimeUnit unit) {
            return result;
        }
    }
}
