package org.maxkey.crypto;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import org.dromara.maxkey.crypto.AesGcmUtil;
import org.dromara.maxkey.crypto.HexUtils;
import org.junit.jupiter.api.Test;

public class AesGcmUtilTest {
    // 测试主方法
    public static void main(String[] args) {
        try {
            // 1. 生成密钥 (实际生产中应从 KMS 或安全配置中获取)
            SecretKey secretKey = AesGcmUtil.generateKey();
            System.out.println("密钥 (HEX): " + HexUtils.bytes2HexString(secretKey.getEncoded()));

            // 2. 准备数据
            String originalText = "这是一条需要被加密的敏感信息！";
            byte[] plaintext = originalText.getBytes(StandardCharsets.UTF_8);
            byte[] aad = (System.currentTimeMillis() + "-test").getBytes(StandardCharsets.UTF_8); // 附加认证数据

            // 3. 加密
            byte[] encryptedData = AesGcmUtil.encrypt(plaintext, secretKey, aad);
            String encryptedHex = HexUtils.bytes2HexString(encryptedData);
            System.out.println("加密后 (HEX): " + encryptedHex);

            // 4. 解密
            byte[] decryptedBytes = AesGcmUtil.decrypt(encryptedData, secretKey, aad);
            String decryptedText = new String(decryptedBytes, StandardCharsets.UTF_8);
            System.out.println("解密后: " + decryptedText);

            // 5. 测试篡改检测 (修改密文的最后一个字节)
            byte[] tamperedData = encryptedData.clone();
            tamperedData[tamperedData.length - 1] ^= 0xFF; // 异或翻转最后 1 字节
            try {
                AesGcmUtil.decrypt(tamperedData, secretKey, aad);
                System.out.println("错误：篡改未被检测到！");
            } catch (javax.crypto.AEADBadTagException e) {
                System.out.println("安全拦截：检测到数据被篡改，拒绝解密！");
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * 测试 Base64 编码的 AES-GCM 加解密
     */
    @Test
    public void testBase64() throws Exception {
        String key = "111bTuQpHCvEOqCy232323232323455676";
        System.out.println("密钥: " + key);

        // 2. 准备数据
        String plaintext = "这是一条需要被加密的敏感信息！";
        String aad = System.currentTimeMillis() + "-test";

        // 3. 加密
        String encryptedData = AesGcmUtil.encryptHex(plaintext, key, aad);
        System.out.println("加密结果(HEX): " + encryptedData);

        // 4. 解密
        String decryptedData = AesGcmUtil.decryptHex(encryptedData, key, aad);
        System.out.println("解密结果: " + decryptedData);
    }
}
