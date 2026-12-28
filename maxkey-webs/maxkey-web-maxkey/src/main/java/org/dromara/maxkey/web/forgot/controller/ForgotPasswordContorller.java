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

package org.dromara.maxkey.web.forgot.controller;

import org.apache.commons.lang3.StringUtils;
import org.dromara.maxkey.authn.jwt.AuthTokenService;
import org.dromara.maxkey.configuration.EmailConfig;
import org.dromara.maxkey.constants.ConstsAct;
import org.dromara.maxkey.constants.ConstsActResult;
import org.dromara.maxkey.constants.ConstsEntryType;
import org.dromara.maxkey.constants.ConstsRegex;
import org.dromara.maxkey.entity.ChangePassword;
import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.cnf.CnfPasswordPolicy;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.password.onetimepwd.AbstractOtpAuthn;
import org.dromara.maxkey.password.onetimepwd.MailOtpAuthnService;
import org.dromara.maxkey.password.sms.SmsOtpAuthnService;
import org.dromara.maxkey.persistence.service.CnfPasswordPolicyService;
import org.dromara.maxkey.persistence.service.HistorySystemLogsService;
import org.dromara.maxkey.persistence.service.UserInfoService;
import org.dromara.maxkey.web.WebContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = {"/forgotpassword"})
public class ForgotPasswordContorller {
    private static Logger logger = LoggerFactory.getLogger(ForgotPasswordContorller.class);

    @Autowired
    EmailConfig emailConfig;

    public class ForgotType {
        public static final int NOTFOUND = 1;
        public static final int EMAIL = 2;
        public static final int MOBILE = 3;
        public static final int CAPTCHAERROR = 4;
    }

    public class PasswordResetResult {
        public static final int SUCCESS = 1;
        public static final int CAPTCHAERROR = 2;
        public static final int PASSWORDERROR = 3;
    }

    @Autowired
    AuthTokenService authTokenService;

    @Autowired
    UserInfoService userInfoService;

    @Autowired
    MailOtpAuthnService mailOtpAuthnService;

    @Autowired
    SmsOtpAuthnService smsOtpAuthnService;

    @Autowired
    HistorySystemLogsService historySystemLogsService;

    @Autowired
    CnfPasswordPolicyService passwordPolicyService;

    @GetMapping(value = {"/passwordpolicy"})
    public Message<CnfPasswordPolicy> passwordpolicy() {
        CnfPasswordPolicy passwordPolicy =
                passwordPolicyService.get(WebContext.getInst().getId());
        // 构建密码强度说明
        passwordPolicyService.buildTipMessage(passwordPolicy);
        return new Message<>(passwordPolicy);
    }

    /**
     * send sms otp
     * @param mobile
     * @param state
     * @param captcha
     * @return
     */
    @GetMapping(value = {"/produceOtp"})
    public Message<ChangePassword> produceOtp(
            @RequestParam String mobile, @RequestParam String state, @RequestParam String captcha) {
        logger.debug("forgotpassword  /forgotpassword/produceOtp.");
        logger.debug(" Mobile {}: ", mobile);
        if (!authTokenService.validateCaptcha(state, captcha)) {
            logger.debug("login captcha valid error.");
            return new Message<>(Message.FAIL);
        }

        ChangePassword change = null;
        logger.debug(
                "Mobile Regex matches {}",
                ConstsRegex.MOBILE_PATTERN.matcher(mobile).matches());
        if (StringUtils.isNotBlank(mobile)
                && ConstsRegex.MOBILE_PATTERN.matcher(mobile).matches()) {
            UserInfo userInfo = userInfoService.findByEmailMobile(mobile);
            if (userInfo != null) {
                change = new ChangePassword(userInfo);
                change.clearPassword();
                AbstractOtpAuthn smsOtpAuthn = smsOtpAuthnService.getByInstId(userInfo.getInstId());
                smsOtpAuthn.produce(userInfo);
                return new Message<>(change);
            }
        }

        return new Message<>(Message.FAIL);
    }

    /**
     * send email otp
     * @param email
     * @param state
     * @param captcha
     * @return
     */
    @GetMapping(value = {"/produceEmailOtp"})
    public Message<ChangePassword> produceEmailOtp(
            @RequestParam String email, @RequestParam String state, @RequestParam String captcha) {
        logger.debug("/forgotpassword/produceEmailOtp Email {} : ", email);
        if (!authTokenService.validateCaptcha(state, captcha)) {
            logger.debug("captcha valid error.");
            return new Message<>(Message.FAIL);
        }

        ChangePassword change = null;
        if (StringUtils.isNotBlank(email)
                && ConstsRegex.EMAIL_PATTERN.matcher(email).matches()) {
            UserInfo userInfo = userInfoService.findByEmailMobile(email);
            if (userInfo != null) {
                change = new ChangePassword(userInfo);
                change.clearPassword();
                AbstractOtpAuthn mailOtpAuthn = mailOtpAuthnService.getMailOtpAuthn(userInfo.getInstId());
                mailOtpAuthn.produce(userInfo);
                return new Message<>(change);
            }
        }
        return new Message<>(Message.FAIL);
    }

    @GetMapping({"/setpassword"})
    public Message<ChangePassword> setPassWord(
            @ModelAttribute ChangePassword changePassword,
            @RequestParam String forgotType,
            @RequestParam String otpCaptcha,
            @RequestParam String state) {
        logger.debug("forgotPassword  /forgotpassword/setpassword.");
        if (authTokenService.validateJwtToken(state)
                && StringUtils.isNotBlank(changePassword.getPassword())
                && changePassword.getPassword().equals(changePassword.getConfirmPassword())) {
            UserInfo loadedUserInfo = userInfoService.get(changePassword.getUserId());
            if (loadedUserInfo != null && validate(loadedUserInfo, forgotType, otpCaptcha)) {
                changePassword.setUsername(loadedUserInfo.getUsername());
                changePassword.setInstId(loadedUserInfo.getInstId());
                if (userInfoService.changePassword(changePassword, true)) {
                    historySystemLogsService.insert(
                            ConstsEntryType.USERINFO,
                            changePassword,
                            ConstsAct.FORGOT_PASSWORD,
                            ConstsActResult.SUCCESS,
                            loadedUserInfo);
                    return new Message<>(Message.SUCCESS);
                } else {
                    return new Message<>(Message.FAIL);
                }
            }
        }
        return new Message<>(Message.FAIL);
    }

    private boolean validate(UserInfo user, String forgotType, String otpCaptcha) {
        if ("email".equalsIgnoreCase(forgotType)) {
            AbstractOtpAuthn mailOtpAuthn = mailOtpAuthnService.getMailOtpAuthn(user.getInstId());
            return mailOtpAuthn != null && mailOtpAuthn.validate(user, otpCaptcha);
        } else if ("mobile".equalsIgnoreCase(forgotType)) {
            AbstractOtpAuthn smsOtpAuthn = smsOtpAuthnService.getByInstId(user.getInstId());
            return smsOtpAuthn != null && smsOtpAuthn.validate(user, otpCaptcha);
        }
        return false;
    }
}
