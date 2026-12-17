package io.github.huutien113.extension.zalo.ui;

import android.graphics.Bitmap;
import android.graphics.Color;

public final class BlurUtils
{
    private BlurUtils()
    {
    }

    public static Bitmap blur(Bitmap bitmap, int radius)
    {
        if (bitmap == null || radius <= 0)
        {
            return bitmap;
        }
        int r = radius;
        if (r < 1)
        {
            r = 1;
        }
        if (r > 25)
        {
            r = 25;
        }
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0)
        {
            return bitmap;
        }

        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[width * height];
        int[] temp = new int[pixels.length];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        boxBlurHorizontal(pixels, temp, width, height, r);
        boxBlurVertical(temp, pixels, width, height, r);
        output.setPixels(pixels, 0, width, 0, 0, width, height);
        return output;
    }

    private static void boxBlurHorizontal(int[] source, int[] target, int width, int height, int radius)
    {
        int window = radius * 2 + 1;
        for (int y = 0; y < height; y = y + 1)
        {
            int row = y * width;
            int a = 0;
            int red = 0;
            int green = 0;
            int blue = 0;
            for (int k = -radius; k <= radius; k = k + 1)
            {
                int pixel = source[row + clamp(k, width)];
                a = a + Color.alpha(pixel);
                red = red + Color.red(pixel);
                green = green + Color.green(pixel);
                blue = blue + Color.blue(pixel);
            }
            for (int x = 0; x < width; x = x + 1)
            {
                target[row + x] = Color.argb(
                    clampByte(a / window),
                    clampByte(red / window),
                    clampByte(green / window),
                    clampByte(blue / window)
                );
                int remove = source[row + clamp(x - radius, width)];
                int add = source[row + clamp(x + radius + 1, width)];
                a = a + Color.alpha(add) - Color.alpha(remove);
                red = red + Color.red(add) - Color.red(remove);
                green = green + Color.green(add) - Color.green(remove);
                blue = blue + Color.blue(add) - Color.blue(remove);
            }
        }
    }

    private static void boxBlurVertical(int[] source, int[] target, int width, int height, int radius)
    {
        int window = radius * 2 + 1;
        for (int x = 0; x < width; x = x + 1)
        {
            int a = 0;
            int red = 0;
            int green = 0;
            int blue = 0;
            for (int k = -radius; k <= radius; k = k + 1)
            {
                int pixel = source[clamp(k, height) * width + x];
                a = a + Color.alpha(pixel);
                red = red + Color.red(pixel);
                green = green + Color.green(pixel);
                blue = blue + Color.blue(pixel);
            }
            for (int y = 0; y < height; y = y + 1)
            {
                target[y * width + x] = Color.argb(
                    clampByte(a / window),
                    clampByte(red / window),
                    clampByte(green / window),
                    clampByte(blue / window)
                );
                int remove = source[clamp(y - radius, height) * width + x];
                int add = source[clamp(y + radius + 1, height) * width + x];
                a = a + Color.alpha(add) - Color.alpha(remove);
                red = red + Color.red(add) - Color.red(remove);
                green = green + Color.green(add) - Color.green(remove);
                blue = blue + Color.blue(add) - Color.blue(remove);
            }
        }
    }

    private static int clamp(int value, int size)
    {
        if (value < 0)
        {
            return 0;
        }
        if (value >= size)
        {
            return size - 1;
        }
        return value;
    }

    private static int clampByte(int value)
    {
        if (value < 0)
        {
            return 0;
        }
        if (value > 255)
        {
            return 255;
        }
        return value;
    }
}
