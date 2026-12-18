/*
 * Copyright [2022] [MaxKey of copyright http://www.maxkey.top]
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

package org.dromara.maxkey.authz.endpoint.adapter;

import java.nio.charset.StandardCharsets;

import org.apache.commons.codec.binary.Hex;
import org.apache.commons.lang3.StringUtils;
import org.dromara.maxkey.authn.SignPrincipal;
import org.dromara.maxkey.constants.ConstsUser;
import org.dromara.maxkey.crypto.Base64Utils;
import org.dromara.maxkey.crypto.ReciprocalUtils;
import org.dromara.maxkey.crypto.password.PasswordReciprocal;
import org.dromara.maxkey.entity.Accounts;
import org.dromara.maxkey.entity.apps.Apps;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.ModelAndView;

public abstract class AbstractAuthorizeAdapter {
    static final Logger _logger = LoggerFactory.getLogger(AbstractAuthorizeAdapter.class);

    protected Apps app;

    protected UserInfo userInfo;

    protected Accounts account;

    protected SignPrincipal principal;

    public abstract Object generateInfo();

    public ModelAndView authorize(ModelAndView modelAndView) {
        return modelAndView;
    }

    public Object sign(Object data, String signatureKey, String signature) {
        return data;
    }

    public Object encrypt(Object data, String algorithmKey, String algorithm) {
        algorithmKey = PasswordReciprocal.getInstance().decoder(algorithmKey);
        _logger.debug("algorithm : {}", algorithm);
        _logger.debug("algorithmKey : {}", algorithmKey);
        data = new String(Hex.encodeHex(data.toString().getBytes(StandardCharsets.UTF_8)));
        byte[] encodeData = ReciprocalUtils.encode(data.toString(), algorithmKey, algorithm);
        String tokenString = Base64Utils.base64UrlEncode(encodeData);
        _logger.trace("Reciprocal then HEX  Token : {}", tokenString);

        return tokenString;
    }

    public static String getValueByUserAttr(UserInfo userInfo, String userAttr) {
        String value = "";
        if (StringUtils.isBlank(userAttr)) {
            value = userInfo.getUsername();
        } else if (ConstsUser.Attr.USERNAME.equalsIgnoreCase(userAttr)) {
            value = userInfo.getUsername();
        } else if (ConstsUser.Attr.USERID.equalsIgnoreCase(userAttr)) {
            value = userInfo.getId();
        } else if (ConstsUser.Attr.EMAIL.equalsIgnoreCase(userAttr)) {
            value = userInfo.getEmail();
        } else if (ConstsUser.Attr.MOBILE.equalsIgnoreCase(userAttr)) {
            value = userInfo.getMobile();
        } else if (ConstsUser.Attr.WORKEMAIL.equalsIgnoreCase(userAttr)) {
            value = userInfo.getWorkEmail();
        } else if (ConstsUser.Attr.WINDOWSACCOUNT.equalsIgnoreCase(userAttr)) {
            value = userInfo.getWindowsAccount();
        } else if (ConstsUser.Attr.EMPLOYEENUMBER.equalsIgnoreCase(userAttr)) {
            value = userInfo.getEmployeeNumber();
        } else {
            value = userInfo.getId();
        }

        if (StringUtils.isBlank(value)) {
            value = userInfo.getUsername();
        }

        return value;
    }

    public String serialize() {
        return "";
    }

    public void setPrincipal(SignPrincipal principal) {
        this.principal = principal;
        this.userInfo = principal.getUserInfo();
    }

    public void setApp(Apps app) {
        this.app = app;
    }

    public void setAccount(Accounts account) {
        this.account = account;
    }
}
