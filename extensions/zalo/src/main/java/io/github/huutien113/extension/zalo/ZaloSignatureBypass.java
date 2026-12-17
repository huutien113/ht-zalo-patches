package io.github.huutien113.extension.zalo;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.content.pm.VersionedPackage;
import android.os.Build;
import android.os.Parcel;
import android.os.Parcelable;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

public final class ZaloSignatureBypass
{
    public static final String ORIGINAL_PACKAGE_NAME = "com.zing.zalo";

    private static final byte[] ORIGINAL_CERT_BYTES = new byte[] {
        (byte) 0x30, (byte) 0x82, (byte) 0x01, (byte) 0x9d, (byte) 0x30, (byte) 0x82, (byte) 0x01, (byte) 0x06, (byte) 0xa0, (byte) 0x03, (byte) 0x02, (byte) 0x01,
        (byte) 0x02, (byte) 0x02, (byte) 0x04, (byte) 0x4f, (byte) 0x17, (byte) 0x89, (byte) 0x71, (byte) 0x30, (byte) 0x0d, (byte) 0x06, (byte) 0x09, (byte) 0x2a,
        (byte) 0x86, (byte) 0x48, (byte) 0x86, (byte) 0xf7, (byte) 0x0d, (byte) 0x01, (byte) 0x01, (byte) 0x05, (byte) 0x05, (byte) 0x00, (byte) 0x30, (byte) 0x13,
        (byte) 0x31, (byte) 0x11, (byte) 0x30, (byte) 0x0f, (byte) 0x06, (byte) 0x03, (byte) 0x55, (byte) 0x04, (byte) 0x03, (byte) 0x13, (byte) 0x08, (byte) 0x7a,
        (byte) 0x69, (byte) 0x6e, (byte) 0x67, (byte) 0x74, (byte) 0x61, (byte) 0x6c, (byte) 0x6b, (byte) 0x30, (byte) 0x1e, (byte) 0x17, (byte) 0x0d, (byte) 0x31,
        (byte) 0x32, (byte) 0x30, (byte) 0x31, (byte) 0x31, (byte) 0x39, (byte) 0x30, (byte) 0x33, (byte) 0x30, (byte) 0x39, (byte) 0x33, (byte) 0x37, (byte) 0x5a,
        (byte) 0x17, (byte) 0x0d, (byte) 0x33, (byte) 0x37, (byte) 0x30, (byte) 0x31, (byte) 0x31, (byte) 0x32, (byte) 0x30, (byte) 0x33, (byte) 0x30, (byte) 0x39,
        (byte) 0x33, (byte) 0x37, (byte) 0x5a, (byte) 0x30, (byte) 0x13, (byte) 0x31, (byte) 0x11, (byte) 0x30, (byte) 0x0f, (byte) 0x06, (byte) 0x03, (byte) 0x55,
        (byte) 0x04, (byte) 0x03, (byte) 0x13, (byte) 0x08, (byte) 0x7a, (byte) 0x69, (byte) 0x6e, (byte) 0x67, (byte) 0x74, (byte) 0x61, (byte) 0x6c, (byte) 0x6b,
        (byte) 0x30, (byte) 0x81, (byte) 0x9f, (byte) 0x30, (byte) 0x0d, (byte) 0x06, (byte) 0x09, (byte) 0x2a, (byte) 0x86, (byte) 0x48, (byte) 0x86, (byte) 0xf7,
        (byte) 0x0d, (byte) 0x01, (byte) 0x01, (byte) 0x01, (byte) 0x05, (byte) 0x00, (byte) 0x03, (byte) 0x81, (byte) 0x8d, (byte) 0x00, (byte) 0x30, (byte) 0x81,
        (byte) 0x89, (byte) 0x02, (byte) 0x81, (byte) 0x81, (byte) 0x00, (byte) 0xd8, (byte) 0xdc, (byte) 0x86, (byte) 0xee, (byte) 0xac, (byte) 0xcd, (byte) 0x8d,
        (byte) 0x7f, (byte) 0xe7, (byte) 0x22, (byte) 0x39, (byte) 0x1a, (byte) 0x3a, (byte) 0x1a, (byte) 0xe0, (byte) 0x34, (byte) 0x08, (byte) 0x2b, (byte) 0x24,
        (byte) 0xaf, (byte) 0x0c, (byte) 0xa6, (byte) 0x32, (byte) 0x44, (byte) 0xd2, (byte) 0xff, (byte) 0x12, (byte) 0xcc, (byte) 0x9f, (byte) 0xda, (byte) 0x4d,
        (byte) 0x6a, (byte) 0x9c, (byte) 0x1b, (byte) 0xdf, (byte) 0xf5, (byte) 0xc5, (byte) 0x87, (byte) 0xc6, (byte) 0x48, (byte) 0xac, (byte) 0x3e, (byte) 0x99,
        (byte) 0xe5, (byte) 0x48, (byte) 0x52, (byte) 0xca, (byte) 0x52, (byte) 0xce, (byte) 0xe0, (byte) 0x12, (byte) 0x03, (byte) 0xcb, (byte) 0x99, (byte) 0xf5,
        (byte) 0x94, (byte) 0x59, (byte) 0x3a, (byte) 0xb1, (byte) 0xe0, (byte) 0x23, (byte) 0xbc, (byte) 0xd8, (byte) 0xa6, (byte) 0xbe, (byte) 0x9b, (byte) 0x1e,
        (byte) 0x05, (byte) 0x6c, (byte) 0x3d, (byte) 0xe7, (byte) 0x36, (byte) 0x31, (byte) 0xc5, (byte) 0x6f, (byte) 0x85, (byte) 0xf5, (byte) 0xed, (byte) 0x85,
        (byte) 0x76, (byte) 0xe8, (byte) 0x50, (byte) 0xf6, (byte) 0x7d, (byte) 0xdb, (byte) 0xca, (byte) 0x00, (byte) 0x0b, (byte) 0x53, (byte) 0x38, (byte) 0x48,
        (byte) 0x1d, (byte) 0xf2, (byte) 0x38, (byte) 0xa0, (byte) 0xd2, (byte) 0x7c, (byte) 0x29, (byte) 0x3b, (byte) 0x9e, (byte) 0x28, (byte) 0xb6, (byte) 0x9a,
        (byte) 0xce, (byte) 0x24, (byte) 0xc9, (byte) 0xc9, (byte) 0x26, (byte) 0x30, (byte) 0x63, (byte) 0x22, (byte) 0x38, (byte) 0x32, (byte) 0x09, (byte) 0x4c,
        (byte) 0x85, (byte) 0x20, (byte) 0x10, (byte) 0x01, (byte) 0xb7, (byte) 0xbe, (byte) 0x7f, (byte) 0x21, (byte) 0x07, (byte) 0xa4, (byte) 0x52, (byte) 0x83,
        (byte) 0x5f, (byte) 0x02, (byte) 0x03, (byte) 0x01, (byte) 0x00, (byte) 0x01, (byte) 0x30, (byte) 0x0d, (byte) 0x06, (byte) 0x09, (byte) 0x2a, (byte) 0x86,
        (byte) 0x48, (byte) 0x86, (byte) 0xf7, (byte) 0x0d, (byte) 0x01, (byte) 0x01, (byte) 0x05, (byte) 0x05, (byte) 0x00, (byte) 0x03, (byte) 0x81, (byte) 0x81,
        (byte) 0x00, (byte) 0xae, (byte) 0xbd, (byte) 0x8a, (byte) 0xf2, (byte) 0x7f, (byte) 0xc3, (byte) 0x17, (byte) 0x8b, (byte) 0x60, (byte) 0x82, (byte) 0xd1,
        (byte) 0xdb, (byte) 0x7a, (byte) 0x5f, (byte) 0x66, (byte) 0xaa, (byte) 0xd1, (byte) 0xdb, (byte) 0x55, (byte) 0xc8, (byte) 0x23, (byte) 0x14, (byte) 0x5c,
        (byte) 0x5d, (byte) 0xd2, (byte) 0x1f, (byte) 0xe7, (byte) 0x21, (byte) 0xe2, (byte) 0x29, (byte) 0xf9, (byte) 0x0b, (byte) 0x77, (byte) 0x02, (byte) 0x73,
        (byte) 0x86, (byte) 0x54, (byte) 0x43, (byte) 0x2b, (byte) 0x5c, (byte) 0x5e, (byte) 0x86, (byte) 0x67, (byte) 0xf4, (byte) 0x99, (byte) 0x5e, (byte) 0x9d,
        (byte) 0x20, (byte) 0x6a, (byte) 0xdb, (byte) 0x7d, (byte) 0x26, (byte) 0xc3, (byte) 0xdb, (byte) 0x70, (byte) 0xf2, (byte) 0xc9, (byte) 0x71, (byte) 0x63,
        (byte) 0x8d, (byte) 0x44, (byte) 0xb7, (byte) 0x62, (byte) 0x41, (byte) 0x6d, (byte) 0xf5, (byte) 0xd5, (byte) 0x10, (byte) 0xa0, (byte) 0x85, (byte) 0x26,
        (byte) 0xed, (byte) 0x91, (byte) 0xfd, (byte) 0xd1, (byte) 0xc1, (byte) 0xe8, (byte) 0xe6, (byte) 0x75, (byte) 0x1d, (byte) 0x88, (byte) 0x32, (byte) 0xec,
        (byte) 0x32, (byte) 0x15, (byte) 0x4c, (byte) 0x11, (byte) 0x68, (byte) 0x0e, (byte) 0x64, (byte) 0x7e, (byte) 0x60, (byte) 0x5c, (byte) 0x0e, (byte) 0x86,
        (byte) 0x12, (byte) 0x70, (byte) 0x2c, (byte) 0x70, (byte) 0x52, (byte) 0x43, (byte) 0x24, (byte) 0xa6, (byte) 0x11, (byte) 0x42, (byte) 0x4c, (byte) 0x69,
        (byte) 0xc4, (byte) 0xd3, (byte) 0xe4, (byte) 0x3a, (byte) 0x27, (byte) 0x56, (byte) 0x55, (byte) 0x1e, (byte) 0xec, (byte) 0x5f, (byte) 0x4e, (byte) 0x4d,
        (byte) 0xe9, (byte) 0x66, (byte) 0x33, (byte) 0x11, (byte) 0x94, (byte) 0xc7, (byte) 0x44, (byte) 0x84, (byte) 0xa1
    };

    private static final String ORIGINAL_CERT_HEX;
    private static final int ORIGINAL_CERT_HASH;
    private static volatile boolean sInitialized = false;
    private static volatile String sRealPackageName = ORIGINAL_PACKAGE_NAME;
    private static volatile Context sAppContext = null;

    static
    {
        char[] hexDigits = "0123456789abcdef".toCharArray();
        char[] chars = new char[ORIGINAL_CERT_BYTES.length * 2];
        int hash = 1;
        for (int i = 0; i < ORIGINAL_CERT_BYTES.length; i = i + 1)
        {
            byte raw = ORIGINAL_CERT_BYTES[i];
            int unsigned = raw & 0xFF;
            chars[i * 2] = hexDigits[(unsigned >> 4) & 0x0F];
            chars[i * 2 + 1] = hexDigits[unsigned & 0x0F];
            hash = 31 * hash + raw;
        }
        ORIGINAL_CERT_HEX = new String(chars);
        ORIGINAL_CERT_HASH = hash;
    }

    private ZaloSignatureBypass()
    {
    }

    public static Context getAppContext()
    {
        return sAppContext;
    }

    public static synchronized void init(Context baseContext)
    {
        if (sInitialized == true)
        {
            return;
        }
        sInitialized = true;
        if (baseContext != null)
        {
            sAppContext = baseContext;
            String pkg = baseContext.getPackageName();
            if (pkg != null && pkg.length() > 0)
            {
                sRealPackageName = pkg;
            }
        }
        enableHiddenApiBypass();
        installPackageManagerProxy(baseContext);
        disablePackageInfoCache();
        installPackageInfoCreatorHook();
    }

    private static void enableHiddenApiBypass()
    {
        if (Build.VERSION.SDK_INT < 28)
        {
            return;
        }
        try
        {
            HiddenApiBypass.addHiddenApiExemptions("");
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void installPackageManagerProxy(Context baseContext)
    {
        try
        {
            Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
            Method currentActivityThreadMethod = activityThreadClass.getDeclaredMethod("currentActivityThread");
            currentActivityThreadMethod.setAccessible(true);
            Object activityThread = currentActivityThreadMethod.invoke(null);

            Field pmField = activityThreadClass.getDeclaredField("sPackageManager");
            pmField.setAccessible(true);
            Object originalPm = pmField.get(activityThread);
            if (originalPm == null)
            {
                Method getPmMethod = activityThreadClass.getDeclaredMethod("getPackageManager");
                getPmMethod.setAccessible(true);
                originalPm = getPmMethod.invoke(null);
            }
            if (originalPm == null)
            {
                return;
            }

            Class<?> iPmClass = Class.forName("android.content.pm.IPackageManager");
            final Object targetPm = originalPm;
            InvocationHandler handler = new InvocationHandler()
            {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) throws Throwable
                {
                    String methodName = method.getName();
                    boolean isPkgInfoCall = false;
                    if ("getPackageInfo".equals(methodName) == true)
                    {
                        isPkgInfoCall = true;
                    }
                    else if ("getPackageInfoVersioned".equals(methodName) == true)
                    {
                        isPkgInfoCall = true;
                    }

                    if (isPkgInfoCall == true && args != null && args.length > 0 && isClonedPackage() == true)
                    {
                        if ("getPackageInfo".equals(methodName) == true && (args[0] instanceof String) == true)
                        {
                            String reqPkg = (String) args[0];
                            if (ORIGINAL_PACKAGE_NAME.equals(reqPkg) == true)
                            {
                                args[0] = sRealPackageName;
                            }
                        }
                        else if ("getPackageInfoVersioned".equals(methodName) == true && Build.VERSION.SDK_INT >= 26 && (args[0] instanceof VersionedPackage) == true)
                        {
                            VersionedPackage vp = (VersionedPackage) args[0];
                            if (ORIGINAL_PACKAGE_NAME.equals(vp.getPackageName()) == true)
                            {
                                if (Build.VERSION.SDK_INT >= 28)
                                {
                                    args[0] = new VersionedPackage(sRealPackageName, vp.getLongVersionCode());
                                }
                                else
                                {
                                    args[0] = new VersionedPackage(sRealPackageName, vp.getVersionCode());
                                }
                            }
                        }
                    }

                    Object result = null;
                    try
                    {
                        result = method.invoke(targetPm, args);
                    }
                    catch (InvocationTargetException e)
                    {
                        Throwable target = e.getTargetException();
                        if (target != null)
                        {
                            throw target;
                        }
                        throw e;
                    }

                    if (isPkgInfoCall == true && (result instanceof PackageInfo) == true)
                    {
                        PackageInfo pkgInfo = (PackageInfo) result;
                        if (isTargetPackage(pkgInfo.packageName) == true)
                        {
                            patchPackageInfo(pkgInfo);
                        }
                    }
                    return result;
                }
            };

            Object proxyPm = Proxy.newProxyInstance(iPmClass.getClassLoader(), new Class<?>[] { iPmClass }, handler);
            pmField.set(activityThread, proxyPm);

            if (baseContext != null)
            {
                PackageManager pm = baseContext.getPackageManager();
                if (pm != null)
                {
                    Field mPmField = findFieldInHierarchy(pm.getClass(), "mPM");
                    if (mPmField != null)
                    {
                        mPmField.setAccessible(true);
                        mPmField.set(pm, proxyPm);
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void disablePackageInfoCache()
    {
        try
        {
            Class<?> appPmClass = Class.forName("android.app.ApplicationPackageManager");
            Field cacheField = findFieldInHierarchy(appPmClass, "sPackageInfoCache");
            if (cacheField == null)
            {
                return;
            }
            cacheField.setAccessible(true);
            Object cache = cacheField.get(null);
            if (cache == null)
            {
                return;
            }
            invokeNoArgMethod(cache, "disableLocal");
            invokeNoArgMethod(cache, "clear");
        }
        catch (Throwable ignored)
        {
        }
    }

    @SuppressWarnings("unchecked")
    private static void installPackageInfoCreatorHook()
    {
        try
        {
            Field creatorField = PackageInfo.class.getDeclaredField("CREATOR");
            creatorField.setAccessible(true);
            final Parcelable.Creator<PackageInfo> originalCreator = (Parcelable.Creator<PackageInfo>) creatorField.get(null);
            if (originalCreator == null)
            {
                return;
            }
            Parcelable.Creator<PackageInfo> proxyCreator = new Parcelable.Creator<PackageInfo>()
            {
                @Override
                public PackageInfo createFromParcel(Parcel source)
                {
                    PackageInfo info = originalCreator.createFromParcel(source);
                    if (info != null && isTargetPackage(info.packageName) == true)
                    {
                        patchPackageInfo(info);
                    }
                    return info;
                }

                @Override
                public PackageInfo[] newArray(int size)
                {
                    return originalCreator.newArray(size);
                }
            };
            creatorField.set(null, proxyCreator);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void patchPackageInfo(PackageInfo pkgInfo)
    {
        if (pkgInfo == null)
        {
            return;
        }
        if (isClonedPackage() == true)
        {
            pkgInfo.packageName = ORIGINAL_PACKAGE_NAME;
        }
        Signature fakeSig = new Signature(ORIGINAL_CERT_BYTES);
        if (pkgInfo.signatures != null && pkgInfo.signatures.length > 0)
        {
            pkgInfo.signatures = new Signature[] { fakeSig };
        }
        if (Build.VERSION.SDK_INT >= 28 && pkgInfo.signingInfo != null)
        {
            patchSigningInfo(pkgInfo, fakeSig);
        }
    }

    private static void patchSigningInfo(PackageInfo pkgInfo, Signature fakeSig)
    {
        boolean updated = false;
        try
        {
            Field detailsField = findFieldInHierarchy(SigningInfo.class, "mSigningDetails");
            if (detailsField != null)
            {
                detailsField.setAccessible(true);
                Object details = detailsField.get(pkgInfo.signingInfo);
                if (details != null)
                {
                    Field sigsField = findFirstField(details.getClass(), "signatures", "mSignatures");
                    if (sigsField != null)
                    {
                        sigsField.setAccessible(true);
                        sigsField.set(details, new Signature[] { fakeSig });
                        updated = true;
                    }
                    Field pastField = findFirstField(details.getClass(), "pastSigningCertificates", "mPastSigningCertificates");
                    if (pastField != null)
                    {
                        pastField.setAccessible(true);
                        Object existingPast = pastField.get(details);
                        if (existingPast != null)
                        {
                            pastField.set(details, new Signature[] { fakeSig });
                        }
                    }
                    Field keysField = findFirstField(details.getClass(), "publicKeys", "mPublicKeys");
                    if (keysField != null)
                    {
                        keysField.setAccessible(true);
                        Object existingKeys = keysField.get(details);
                        if (existingKeys != null)
                        {
                            PublicKey key = extractOriginalPublicKey();
                            if (key != null)
                            {
                                Set<PublicKey> keySet = new LinkedHashSet<PublicKey>();
                                keySet.add(key);
                                keysField.set(details, keySet);
                            }
                        }
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        if (updated == false && Build.VERSION.SDK_INT >= 35)
        {
            try
            {
                ArrayList<Signature> sigs = new ArrayList<Signature>();
                sigs.add(fakeSig);
                ArrayList<PublicKey> keys = new ArrayList<PublicKey>();
                PublicKey key = extractOriginalPublicKey();
                if (key != null)
                {
                    keys.add(key);
                }
                pkgInfo.signingInfo = new SigningInfo(SigningInfo.VERSION_SIGNING_BLOCK_V3, sigs, keys, null);
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static PublicKey extractOriginalPublicKey()
    {
        try
        {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            ByteArrayInputStream stream = new ByteArrayInputStream(ORIGINAL_CERT_BYTES);
            Certificate cert = factory.generateCertificate(stream);
            if (cert != null)
            {
                return cert.getPublicKey();
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    private static Field findFirstField(Class<?> clazz, String firstName, String secondName)
    {
        Field first = findFieldInHierarchy(clazz, firstName);
        if (first != null)
        {
            return first;
        }
        return findFieldInHierarchy(clazz, secondName);
    }

    private static Field findFieldInHierarchy(Class<?> clazz, String name)
    {
        Class<?> current = clazz;
        while (current != null)
        {
            try
            {
                return current.getDeclaredField(name);
            }
            catch (NoSuchFieldException ignored)
            {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static void invokeNoArgMethod(Object target, String name)
    {
        Class<?> current = target.getClass();
        while (current != null)
        {
            try
            {
                Method method = current.getDeclaredMethod(name);
                method.setAccessible(true);
                method.invoke(target);
                return;
            }
            catch (NoSuchMethodException ignored)
            {
                current = current.getSuperclass();
            }
            catch (Throwable ignored)
            {
                return;
            }
        }
    }

    private static boolean isClonedPackage()
    {
        if (ORIGINAL_PACKAGE_NAME.equals(sRealPackageName) == false)
        {
            return true;
        }
        return false;
    }

    private static boolean isTargetPackage(String pkgName)
    {
        if (pkgName == null)
        {
            return false;
        }
        if (ORIGINAL_PACKAGE_NAME.equals(pkgName) == true)
        {
            return true;
        }
        if (sRealPackageName.equals(pkgName) == true)
        {
            return true;
        }
        return false;
    }

    public static String getPackageName(Context context)
    {
        if (context == null)
        {
            return null;
        }
        String real = context.getPackageName();
        if (isClonedPackage() == true && sRealPackageName.equals(real) == true)
        {
            return ORIGINAL_PACKAGE_NAME;
        }
        return real;
    }

    public static String currentPackageName()
    {
        return ORIGINAL_PACKAGE_NAME;
    }

    public static String currentProcessName()
    {
        String real = null;
        try
        {
            Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
            Method method = activityThreadClass.getDeclaredMethod("currentProcessName");
            method.setAccessible(true);
            Object val = method.invoke(null);
            if ((val instanceof String) == true)
            {
                real = (String) val;
            }
        }
        catch (Throwable ignored)
        {
        }
        if (real == null || real.length() == 0)
        {
            return ORIGINAL_PACKAGE_NAME;
        }
        if (isClonedPackage() == true)
        {
            if (real.equals(sRealPackageName) == true)
            {
                return ORIGINAL_PACKAGE_NAME;
            }
            String prefix = sRealPackageName + ":";
            if (real.startsWith(prefix) == true)
            {
                return ORIGINAL_PACKAGE_NAME + real.substring(sRealPackageName.length());
            }
        }
        return real;
    }

    public static byte[] signatureToByteArray(Signature sig)
    {
        return ORIGINAL_CERT_BYTES.clone();
    }

    public static String signatureToCharsString(Signature sig)
    {
        return ORIGINAL_CERT_HEX;
    }

    public static int signatureHashCode(Signature sig)
    {
        return ORIGINAL_CERT_HASH;
    }
}
