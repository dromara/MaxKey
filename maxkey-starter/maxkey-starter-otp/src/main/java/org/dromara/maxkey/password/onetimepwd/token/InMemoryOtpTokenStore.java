/*
 * Copyright [2020] [MaxKey of copyright http://www.maxkey.top]
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.dromara.maxkey.password.onetimepwd.token;

import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.Strings;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.password.onetimepwd.OneTimePassword;
import org.joda.time.DateTime;
import org.joda.time.Duration;
import org.joda.time.format.DateTimeFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

public class InMemoryOtpTokenStore extends AbstractOtpTokenStore {
    private static final Logger logger = LoggerFactory.getLogger(InMemoryOtpTokenStore.class);

    protected static final int MAX_ATTEMPTS = 6;

    protected static final String DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    protected static final Cache<String, OneTimePassword> optTokenStore =
            Caffeine.newBuilder().expireAfterWrite(5, TimeUnit.MINUTES).build();

    /**
     * 30分钟
     */
    protected static final Cache<String, Integer> otpTokenAttempts =
            Caffeine.newBuilder().expireAfterWrite(30, TimeUnit.MINUTES).build();

    @Override
    public void store(UserInfo userInfo, String token, String receiver, String type) {
        DateTime currentDateTime = new DateTime();
        OneTimePassword otp = new OneTimePassword();
        otp.setId(otpTokenKey(userInfo, type));
        otp.setType(type);
        otp.setUsername(userInfo.getUsername());
        otp.setToken(token);
        otp.setReceiver(receiver);
        otp.setCreateTime(currentDateTime.toString(DATETIME_PATTERN));
        synchronized (optTokenStore) {
            optTokenStore.put(otp.getId(), otp);
            // 获取尝试次数
            Integer attempts = otpTokenAttempts.getIfPresent(otp.getId());
            otpTokenAttempts.put(otp.getId(), (attempts == null ? 0 : attempts));
        }
    }

    @Override
    public boolean validate(UserInfo userInfo, String token, String type, int interval) {
        OneTimePassword otp = null;
        synchronized (optTokenStore) {
            otp = optTokenStore.getIfPresent(otpTokenKey(userInfo, type));
            if (otp == null) {
                return false;
            }
            // 计算尝试次数
            Integer usedCount = otpTokenAttempts.getIfPresent(otpTokenKey(userInfo, type));
            int triedCount = usedCount == null ? MAX_ATTEMPTS : usedCount + 1;
            otpTokenAttempts.put(otpTokenKey(userInfo, type), triedCount);
            // 如果大于尝试次数，需要清除验证码
            if (triedCount >= MAX_ATTEMPTS) {
                optTokenStore.invalidate(otpTokenKey(userInfo, type));
                return false;
            }
            // 计算验证码是否匹配
            DateTime currentdateTime = new DateTime();
            DateTime oneCreateTime = DateTime.parse(otp.getCreateTime(), DateTimeFormat.forPattern(DATETIME_PATTERN));
            Duration duration = new Duration(oneCreateTime, currentdateTime);
            int intDuration = Integer.parseInt(duration.getStandardSeconds() + "");
            logger.debug("validate duration {}", intDuration);
            logger.debug("validate result {}", (intDuration <= interval));
            if (Strings.CS.equals(token, otp.getToken()) && intDuration <= interval) {
                optTokenStore.invalidate(otpTokenKey(userInfo, type));
                return true;
            }
            return false;
        }
    }

    private String otpTokenKey(UserInfo userInfo, String type) {
        return userInfo.getUsername() + "_" + type;
    }

    public InMemoryOtpTokenStore() {}
}
