/*
 * Copyright [2021] [MaxKey of copyright http://www.maxkey.top]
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

package org.dromara.maxkey.web.config.controller;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.dromara.maxkey.authn.annotation.CurrentUser;
import org.dromara.maxkey.crypto.password.PasswordReciprocal;
import org.dromara.maxkey.entity.Connectors;
import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.Synchronizers;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.SynchronizersService;
import org.dromara.maxkey.synchronizer.ISynchronizerService;
import org.dromara.maxkey.util.StrUtils;
import org.dromara.maxkey.web.WebContext;
import org.quartz.CronExpression;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = {"/config/synchronizers"})
public class SynchronizersController {
    static final Logger logger = LoggerFactory.getLogger(SynchronizersController.class);

    @Autowired
    SynchronizersService synchronizersService;

    @GetMapping(value = {"/fetch"})
    public Message<?> fetch(Synchronizers synchronizers, @CurrentUser UserInfo currentUser) {
        logger.debug("fetch {}", synchronizers);
        synchronizers.setInstId(currentUser.getInstId());
        return new Message<>(synchronizersService.fetchPageResults(synchronizers));
    }

    @GetMapping(value = {"/get/{id}"})
    public Message<?> get(@PathVariable String id, @CurrentUser UserInfo currentUser) {
        Synchronizers synchronizers = synchronizersService.get(id, currentUser.getInstId());
        synchronizers.setCredentials(PasswordReciprocal.getInstance().decoder(synchronizers.getCredentials()));
        return new Message<>(synchronizers);
    }

    @PostMapping(value = {"/add"})
    public Message<?> add(@RequestBody Synchronizers synchronizers, @CurrentUser UserInfo currentUser) {
        logger.debug("-add  : {}", synchronizers);
        synchronizers.setInstId(currentUser.getInstId());
        if (StringUtils.isNotBlank(synchronizers.getCredentials())) {
            synchronizers.setCredentials(PasswordReciprocal.getInstance().encode(synchronizers.getCredentials()));
        }
        // Cron 表达式验证，如果不为空，则必须是有效的 Cron 表达式
        if (!StringUtils.isNotBlank(synchronizers.getScheduler())
                && !CronExpression.isValidExpression(synchronizers.getScheduler())) {
            return Message.failed("Cron 表达式无效");
        }
        if (synchronizersService.insert(synchronizers)) {
            return new Message<Synchronizers>(Message.SUCCESS);
        } else {
            return new Message<Synchronizers>(Message.FAIL);
        }
    }

    @PutMapping(value = {"/update"})
    public Message<?> update(@RequestBody Synchronizers synchronizers, @CurrentUser UserInfo currentUser) {
        logger.debug("-update  : {}", synchronizers);
        synchronizers.setInstId(currentUser.getInstId());
        synchronizers.setCredentials(PasswordReciprocal.getInstance().encode(synchronizers.getCredentials()));
        // Cron 表达式验证，如果不为空，则必须是有效的 Cron 表达式
        if (!StringUtils.isNotBlank(synchronizers.getScheduler())
                && !CronExpression.isValidExpression(synchronizers.getScheduler())) {
            return Message.failed("Cron 表达式无效");
        }
        if (synchronizersService.update(synchronizers)) {
            return new Message<Synchronizers>(Message.SUCCESS);
        } else {
            return new Message<Synchronizers>(Message.FAIL);
        }
    }

    @DeleteMapping(value = {"/delete"})
    public Message<?> delete(@RequestParam List<String> ids, @CurrentUser UserInfo currentUser) {
        logger.debug("-delete  ids : {} ", ids);
        if (synchronizersService.deleteBatch(ids, currentUser.getInstId())) {
            return new Message<Connectors>(Message.SUCCESS);
        } else {
            return new Message<Connectors>(Message.FAIL);
        }
    }

    @GetMapping(value = {"/synchr"})
    public Message<?> synchr(@RequestParam String id, @CurrentUser UserInfo currentUser) {
        logger.debug("-sync ids : {}", id);

        List<String> ids = StrUtils.string2List(id, ",");
        try {
            for (String sysId : ids) {
                Synchronizers synchronizer = synchronizersService.get(sysId, currentUser.getInstId());
                synchronizer.setCredentials(PasswordReciprocal.getInstance().decoder(synchronizer.getCredentials()));
                logger.debug("synchronizer {}", synchronizer);
                ISynchronizerService synchronizerService =
                        WebContext.getBean(synchronizer.getService(), ISynchronizerService.class);
                if (synchronizerService != null) {
                    synchronizerService.setSynchronizer(synchronizer);
                    synchronizerService.sync();
                } else {
                    logger.info("synchronizer {} not exist .", synchronizer.getService());
                }
            }
        } catch (Exception e) {
            logger.error("synchronizer Exception ", e);
            return new Message<Synchronizers>(Message.FAIL);
        }
        return new Message<Synchronizers>(Message.SUCCESS);
    }
}
