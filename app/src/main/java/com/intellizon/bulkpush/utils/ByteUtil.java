package com.intellizon.bulkpush.utils;

import androidx.annotation.CheckResult;
import androidx.annotation.Size;

import java.math.BigInteger;
import java.util.ArrayList;

/**
 * 字节转换帮助类.
 */
public abstract class ByteUtil {

    private static final char[] HEX_ARRAY = "0123456789ABCDEF".toCharArray();

    public static short getUnSignedByte(byte val) {
        return (short) (val & 0xff);
    }

    public static long getLongFromBytes(byte b1, byte b2, byte b3, byte b4) {
        return b1 & 0xff | (long) ((b2 & 0xff) << 8) | (long) ((b3 & 0xff) << 16) | (long) ((b4 & 0xff) << 24);
    }

    /**
     * little endian ordered data
     * @return
     */
    public static int getIntFromBytesLittleEndian(byte low, byte b2, byte b3, byte b4) {
        return low & 0xff | (b2 & 0xff) << 8 | (b3 & 0xff) << 16 | (b4 & 0xff) << 24;
    }

    public static int getIntFromBytes(@Size(4) byte[] bytes) {
        return getIntFromBytesLittleEndian(bytes[0], bytes[1], bytes[2], bytes[3]);
    }

    public static int getIntFromBytes(byte low, byte high) {
        return (low & 0xff) | (high & 0xff) << 8;
    }

    public static int getShortFromBytes(byte b1, byte b2) {
        return getIntFromBytes(b1, b2) & 0xffff;
    }

    /**
     * @param s short
     * @return 低位在前，高位在后
     */
    @CheckResult
    @Size(2)
    public static byte[] convertShortToBytes(short s) {
        byte[] ret = new byte[2];
        ret[0] = (byte) s;
        ret[1] = (byte) (s >> 8);
        return ret;
    }

    @CheckResult
    @Size(4)
    public static byte[] convertIntToBytes(int s) {
        byte[] ret = new byte[4];
        ret[0] = (byte) s;
        ret[1] = (byte) (s >> 8);
        ret[2] = (byte) (s >> 16);
        ret[3] = (byte) (s >> 24);
        return ret;
    }

    @CheckResult
    @Size(4)
    public static byte[] convertIntToBytesBigEndian(int s) {
        byte[] ret = new byte[4];
        ret[3] = (byte) s;
        ret[2] = (byte) (s >> 8);
        ret[1] = (byte) (s >> 16);
        ret[0] = (byte) (s >> 24);
        return ret;
    }

    public static String bytesToHex(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        return String.format("%0" + (bytes.length * 2) + "X", new BigInteger(1, bytes));
    }

    /**
     * @param raw
     * @return
     */
    public static String bytesToHex(ArrayList<Byte> raw) {
        if (raw == null) {
            return null;
        }
        char[] hexChars = new char[raw.size() * 2];
        for (int j = 0; j < raw.size(); j++) {
            int v = raw.get(j) & 0xFF;
            hexChars[j * 2] = HEX_ARRAY[v >>> 4];
            hexChars[j * 2 + 1] = HEX_ARRAY[v & 0x0F];
        }
        return new String(hexChars);
    }

    public static String byteToHex(byte b) {
        char[] hexChars = new char[2];
        int v = b & 0xFF;
        hexChars[0] = HEX_ARRAY[v >>> 4];
        hexChars[1] = HEX_ARRAY[v & 0x0F];
        return new String(hexChars);
    }

    /**
     * 消除负数.
     * byte是一个字节保存的，有8个位，即8个0、1
     * 8位的第一个位是符号位，
     * 也就是说0000 0001代表的是数字1
     * 1000 0000代表的就是-1
     * 所以正数最大位0111 1111，也就是数字127
     * 负数最大为1111 1111，也就是数字-128
     *
     * @param b
     * @return
     */
    public static int byteToHexInt(byte b) {
        return b & 0xff;
    }

    public static byte hexToByte(String txt) {
        if (txt.length() > 2) {
            return 0;
        } else {
            int value = Integer.parseInt(txt, 16);
            return (byte) (value & 0xff);
        }
    }

    public static byte[] hexToBytes(String txts) {
        if (txts.length() % 2 == 1) {
            txts = "0" + txts;
        }
        byte[] valuse = new byte[txts.length() / 2];
        for (int i = 0; i < txts.length(); i = i + 2) {
            valuse[i / 2] = hexToByte(txts.substring(i, i + 2));
        }
        return valuse;
    }

    public static boolean isSame(byte[] src, byte[] dst, int len) {
        boolean success = true;
        for (byte i = 0; i < len; i++) {
            if (src[i] != dst[i]) {
                success = false;
                break;
            }
        }
        return success;
    }


    /**
     * 一个byte中某一位是否为1，
     *
     * @param source
     * @param index
     * @return
     */
    public static boolean isBitOne(byte source, byte index) {
        return ((source & index) == index);
    }

    /**
     * 0x35 -> byte[]{0, 0, 1, 1, 0, 1, 0, 1}
     *
     * @param oneByte 0x35
     * @return byte[]{0, 0, 1, 1, 0, 1, 0, 1}
     */
    public static byte[] decode1ByteTo8Bits(byte oneByte) {
        byte[] array = new byte[8];
        for (int i = 7; i >= 0; i--) {
            array[i] = (byte) (oneByte & 1);
            oneByte = (byte) (oneByte >> 1);
        }
        return array;
    }

    /**
     * String "00110101" -> 0x35
     *
     * @param oneByteStr 类似 00110101
     * @return 0x35
     */
    public static byte encode8BitsTo1Byte(String oneByteStr) {
        int re, len;
        if (null == oneByteStr) {
            return 0;
        }
        len = oneByteStr.length();
        if (len != 4 && len != 8) {
            return 0;
        }
        if (len == 8) { // 8 bit处理
            if (oneByteStr.charAt(0) == '0') { // 正数
                re = Integer.parseInt(oneByteStr, 2);
            } else { // 负数
                re = Integer.parseInt(oneByteStr, 2) - 256;
            }
        } else { // 4 bit处理
            re = Integer.parseInt(oneByteStr, 2);
        }
        return (byte) re;
    }


    /**
     * byte[]{0, 0, 1, 1, 0, 1, 0, 1} -> 0x35
     *
     * @param byteStr byte[]{0, 0, 1, 1, 0, 1, 0, 1}
     * @return 0x35
     */
    public static byte encode8BitsTo1Byte(byte[] byteStr) {
        if (byteStr == null || byteStr.length == 0) {
            return 0;
        }
        StringBuilder oneByteStr = new StringBuilder();
        for (int i = 0; i < byteStr.length; i++) {
            oneByteStr.append((int) byteStr[i]);
        }
        return encode8BitsTo1Byte(oneByteStr.toString());
    }
}
