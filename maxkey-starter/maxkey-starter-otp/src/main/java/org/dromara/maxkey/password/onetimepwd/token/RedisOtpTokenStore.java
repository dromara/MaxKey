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

import org.apache.commons.lang3.Strings;
import org.dromara.maxkey.constants.ConstsTimeInterval;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.password.onetimepwd.OneTimePassword;
import org.dromara.maxkey.persistence.redis.RedisConnection;
import org.dromara.maxkey.persistence.redis.RedisConnectionFactory;
import org.joda.time.DateTime;

public class RedisOtpTokenStore extends AbstractOtpTokenStore {

    protected int validitySeconds = ConstsTimeInterval.ONE_MINUTE * 5;

    protected int validityAttemptsSeconds = ConstsTimeInterval.ONE_MINUTE * 30;

    protected static final int MAX_ATTEMPTS = 6;

    public static final String PREFIX = "mxk:otp:";

    RedisConnectionFactory connectionFactory;

    public RedisOtpTokenStore(RedisConnectionFactory connectionFactory) {
        super();
        this.connectionFactory = connectionFactory;
    }

    @Override
    public void store(UserInfo userInfo, String token, String receiver, String type) {
        DateTime currentDateTime = new DateTime();
        OneTimePassword otp = new OneTimePassword();
        otp.setId(userInfo.getUsername() + ":" + type);
        otp.setType(type);
        otp.setUsername(userInfo.getUsername());
        otp.setToken(token);
        otp.setReceiver(receiver);
        otp.setCreateTime(currentDateTime.toString("yyyy-MM-dd HH:mm:ss"));
        RedisConnection conn = connectionFactory.getConnection();
        conn.setexObject(otpTokenKey(userInfo, type), validitySeconds, otp);
        conn.incr(otpTokenKeyAttempts(userInfo, type), validityAttemptsSeconds);
        conn.close();
    }

    @Override
    public boolean validate(UserInfo userInfo, String token, String type, int interval) {
        RedisConnection conn = connectionFactory.getConnection();
        OneTimePassword otp = (OneTimePassword) conn.getObject(otpTokenKey(userInfo, type));
        boolean match = false;
        if (otp != null) {
            // 如果大于尝试次数，需要清除验证码
            Long attempts = conn.incr(otpTokenKeyAttempts(userInfo, type), validityAttemptsSeconds);
            if (attempts > MAX_ATTEMPTS) {
                conn.delete(otpTokenKey(userInfo, type));
            } else if (Strings.CS.equals(token, otp.getToken())) {
                match = true;
                conn.delete(otpTokenKey(userInfo, type));
            }
        }
        conn.close();
        return match;
    }

    String otpTokenKey(UserInfo userInfo, String type) {
        return PREFIX + userInfo.getUsername() + ":" + type.toLowerCase();
    }

    String otpTokenKeyAttempts(UserInfo userInfo, String type) {
        return otpTokenKey(userInfo, type) + ":attempts";
    }
}
