package org.dromara.maxkey.crypto;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * AES-GCM 加密工具类
 *
 * AES-GCM 是一种对称加密算法，结合了 AES 算法和 Galois/Counter Mode (GCM) 模式。
 * 它提供了机密性和完整性保护，适用于需要高安全性的场景。
 */
public class AesGcmUtil {
    static final Logger _logger = LoggerFactory.getLogger(AesGcmUtil.class);
    // 算法与模式常量
    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    // 参数长度常量
    private static final int AES_KEY_SIZE = 256; // 256位密钥 (32字节)
    private static final int GCM_IV_LENGTH = 12; // 推荐 IV 长度为 12 字节 (96位)
    private static final int GCM_TAG_LENGTH = 128; // 认证标签长度 128 位 (16字节)

    /**
     * 1. 生成安全的 AES 密钥
     */
    public static SecretKey generateKey() throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance(ALGORITHM);
        keyGen.init(AES_KEY_SIZE, SecureRandom.getInstanceStrong());
        return keyGen.generateKey();
    }

    /**
     * 2. AES-GCM 加密
     * @param plaintext 明文
     * @param key       密钥
     * @param aad       附加认证数据 (可为 null)
     * @return 包含 [IV + 密文 + Tag] 的字节数组
     */
    public static byte[] encrypt(byte[] plaintext, SecretKey key, byte[] aad) throws Exception {
        // 生成随机 IV (必须保证同一密钥下不重复)
        byte[] iv = new byte[GCM_IV_LENGTH];
        SecureRandom.getInstanceStrong().nextBytes(iv);

        // 初始化 Cipher
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.ENCRYPT_MODE, key, spec);

        // 处理 AAD (附加认证数据)
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }

        // 执行加密 (GCM 的 Tag 会自动追加在密文末尾)
        byte[] cipherTextWithTag = cipher.doFinal(plaintext);

        // 拼接 IV + 密文 + Tag，方便传输
        byte[] encryptedData = new byte[GCM_IV_LENGTH + cipherTextWithTag.length];
        System.arraycopy(iv, 0, encryptedData, 0, GCM_IV_LENGTH);
        System.arraycopy(cipherTextWithTag, 0, encryptedData, GCM_IV_LENGTH, cipherTextWithTag.length);

        return encryptedData;
    }

    /**
     * 2. AES-GCM 加密并返回 HEX 编码结果
     * @param plaintext 明文字符串
     * @param secretKey 密钥字符串 (长度应为 32 字节)
     * @param aad       附加认证数据 (可为 null)
     * @return Base64 编码的 [IV + 密文 + Tag]
     */
    public static String encryptHex(String plaintext, String secretKey, String aad) throws Exception {
        byte[] encryptByte = encrypt(
                plaintext.getBytes(StandardCharsets.UTF_8),
                generatorKey(secretKey),
                aad.getBytes(StandardCharsets.UTF_8));
        return HexUtils.bytes2HexString(encryptByte);
    }

    /**
     * 3. AES-GCM 解密
     * @param encryptedData 包含 [IV + 密文 + Tag] 的字节数组
     * @param key           密钥
     * @param aad           附加认证数据 (必须与加密时一致，可为 null)
     * @return 解密后的明文
     */
    public static byte[] decrypt(byte[] encryptedData, SecretKey key, byte[] aad) throws Exception {
        // 分离 IV 和 密文+Tag
        byte[] iv = new byte[GCM_IV_LENGTH];
        byte[] cipherTextWithTag = new byte[encryptedData.length - GCM_IV_LENGTH];

        System.arraycopy(encryptedData, 0, iv, 0, GCM_IV_LENGTH);
        System.arraycopy(encryptedData, GCM_IV_LENGTH, cipherTextWithTag, 0, cipherTextWithTag.length);

        // 初始化 Cipher
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
        cipher.init(Cipher.DECRYPT_MODE, key, spec);

        // 处理 AAD (必须与加密时完全一致)
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }

        // 执行解密与 Tag 校验 (若被篡改会抛出 AEADBadTagException)
        return cipher.doFinal(cipherTextWithTag);
    }

    /**
     * 3. AES-GCM 解密并返回明文字符串
     * @param encryptedData Hex 编码的 [IV + 密文 + Tag]
     * @param secretKey     密钥字符串 (长度应为 32 字节)
     * @param aad           附加认证数据 (必须与加密时一致，可为 null)
     * @return 解密后的明文字符串
     */
    public static String decryptHex(String encryptedData, String secretKey, String aad) throws Exception {
        byte[] decryptBytes = decrypt(
                HexUtils.hex2Bytes(encryptedData), generatorKey(secretKey), aad.getBytes(StandardCharsets.UTF_8));
        return new String(decryptBytes, StandardCharsets.UTF_8);
    }

    /**
     * 生成 AES 密钥对象 (确保长度为 32 字节)
     * @param secretKey 原始密钥字符串
     * @return SecretKey 对象
     */
    private static SecretKey generatorKey(String secretKey) {
        if (secretKey.length() < 32) {
            secretKey = String.format("%-32s", secretKey).replace(' ', '0'); // 补齐到 32 字节
        } else if (secretKey.length() > 32) {
            secretKey = secretKey.substring(0, 32); // 截断到 32 字节
        }
        return new SecretKeySpec(secretKey.getBytes(), ALGORITHM);
    }
}
