package io.github.huutien113.extension.zalo.ui;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.UUID;

public final class ChecksumFileHelper
{
    private ChecksumFileHelper()
    {
    }

    public static class Result
    {
        private final File file;
        private final boolean duplicate;

        public Result(File file, boolean duplicate)
        {
            this.file = file;
            this.duplicate = duplicate;
        }

        public File getFile()
        {
            return file;
        }

        public boolean isDuplicate()
        {
            return duplicate;
        }
    }

    public static Result CopyWithChecksumChecks(ContentResolver resolver, Uri uri, File dir, String extension)
    {
        if (resolver == null || uri == null || dir == null)
        {
            return null;
        }
        File temp = new File(dir, ".tmp_" + UUID.randomUUID().toString().replace("-", ""));
        try
        {
            if (copyStream(resolver.openInputStream(uri), temp) == false)
            {
                return null;
            }
            final String checksum = CalcChecksum(temp);
            if (checksum == null)
            {
                return null;
            }
            File[] existing = dir.listFiles(new FilenameFilter()
            {
                @Override
                public boolean accept(File d, String name)
                {
                    if (name == null)
                    {
                        return false;
                    }
                    return name.startsWith(checksum + ".");
                }
            });
            if (existing != null && existing.length > 0)
            {
                return new Result(existing[0], true);
            }
            File target = new File(dir, checksum + "." + extension);
            if (temp.renameTo(target) == false)
            {
                if (copyStream(new FileInputStream(temp), target) == false)
                {
                    return null;
                }
            }
            return new Result(target, false);
        }
        catch (Throwable ignored)
        {
            return null;
        }
        finally
        {
            try
            {
                temp.delete();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    public static Result CopyWithOriginalNameAndChecksumChecks(ContentResolver resolver, Uri uri, File dir, String preferredName, String extension)
    {
        if (resolver == null || uri == null || dir == null)
        {
            return null;
        }
        File temp = new File(dir, ".tmp_" + UUID.randomUUID().toString().replace("-", ""));
        try
        {
            if (copyStream(resolver.openInputStream(uri), temp) == false)
            {
                return null;
            }
            String checksum = CalcChecksum(temp);
            if (checksum == null)
            {
                return null;
            }
            File[] files = dir.listFiles();
            if (files != null)
            {
                for (int i = 0; i < files.length; i = i + 1)
                {
                    File existing = files[i];
                    if (existing == null || existing.isFile() == false || existing.getName().startsWith(".tmp_") == true)
                    {
                        continue;
                    }
                    String existingHash = CalcChecksum(existing);
                    if (checksum.equals(existingHash) == true)
                    {
                        return new Result(existing, true);
                    }
                }
            }
            String safeBase = sanitizeBaseName(preferredName);
            if (safeBase.isEmpty() == true)
            {
                safeBase = checksum;
            }
            File target = uniqueTargetFile(dir, safeBase, extension);
            if (temp.renameTo(target) == false)
            {
                if (copyStream(new FileInputStream(temp), target) == false)
                {
                    return null;
                }
            }
            return new Result(target, false);
        }
        catch (Throwable ignored)
        {
            return null;
        }
        finally
        {
            try
            {
                temp.delete();
            }
            catch (Throwable ignored)
            {
            }
        }
    }

    private static String sanitizeBaseName(String fileName)
    {
        if (fileName == null)
        {
            return "";
        }
        String name = fileName.trim();
        int dot = name.lastIndexOf('.');
        if (dot > 0)
        {
            name = name.substring(0, dot);
        }
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (name.length() > 80)
        {
            name = name.substring(0, 80).trim();
        }
        return name;
    }

    private static File uniqueTargetFile(File dir, String baseName, String extension)
    {
        File candidate = new File(dir, baseName + "." + extension);
        int index = 1;
        while (candidate.exists() == true)
        {
            candidate = new File(dir, baseName + "_" + index + "." + extension);
            index = index + 1;
        }
        return candidate;
    }

    public static String CalcChecksum(File file)
    {
        if (file == null)
        {
            return null;
        }
        InputStream in = null;
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            in = new FileInputStream(file);
            byte[] buffer = new byte[8192];
            int len = in.read(buffer);
            while (len > 0)
            {
                digest.update(buffer, 0, len);
                len = in.read(buffer);
            }
            byte[] hashBytes = digest.digest();
            StringBuilder sb = new StringBuilder(64);
            for (int i = 0; i < hashBytes.length; i = i + 1)
            {
                int unsignedByte = hashBytes[i] & 0xff;
                sb.append(String.format(Locale.ROOT, "%02x", Integer.valueOf(unsignedByte)));
            }
            return sb.toString();
        }
        catch (Throwable ignored)
        {
            return null;
        }
        finally
        {
            if (in != null)
            {
                try
                {
                    in.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }

    private static boolean copyStream(InputStream source, File target)
    {
        if (source == null || target == null)
        {
            return false;
        }
        OutputStream out = null;
        try
        {
            out = new FileOutputStream(target);
            byte[] buffer = new byte[8192];
            int len = source.read(buffer);
            while (len > 0)
            {
                out.write(buffer, 0, len);
                len = source.read(buffer);
            }
            out.flush();
            if (target.length() > 0L)
            {
                return true;
            }
            return false;
        }
        catch (Throwable ignored)
        {
            try
            {
                target.delete();
            }
            catch (Throwable ignored2)
            {
            }
            return false;
        }
        finally
        {
            try
            {
                source.close();
            }
            catch (Throwable ignored)
            {
            }
            if (out != null)
            {
                try
                {
                    out.close();
                }
                catch (Throwable ignored)
                {
                }
            }
        }
    }
}
