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

package org.dromara.maxkey.web.config.controller;

import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.dromara.maxkey.authn.annotation.CurrentUser;
import org.dromara.maxkey.crypto.password.PasswordReciprocal;
import org.dromara.maxkey.entity.Connectors;
import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.ConnectorsService;
import org.dromara.mybatis.jpa.entity.JpaPageResults;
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
@RequestMapping(value = {"/config/connectors"})
public class ConnectorsController {
    static final Logger logger = LoggerFactory.getLogger(ConnectorsController.class);

    @Autowired
    ConnectorsService connectorsService;

    @GetMapping(value = {"/fetch"})
    public Message<JpaPageResults<Connectors>> fetch(Connectors connector, @CurrentUser UserInfo currentUser) {
        logger.debug("fetch {}", connector);
        connector.setInstId(currentUser.getInstId());
        return new Message<>(connectorsService.fetchPageResults(connector));
    }

    @GetMapping(value = {"/get/{id}"})
    public Message<Connectors> get(@PathVariable String id, @CurrentUser UserInfo currentUser) {
        Connectors connector = connectorsService.get(id, currentUser.getInstId());
        if (StringUtils.isNotBlank(connector.getCredentials())) {
            connector.setCredentials(PasswordReciprocal.getInstance().decoder(connector.getCredentials()));
        }
        return new Message<>(connector);
    }

    @PostMapping(value = {"/add"})
    public Message<Connectors> insert(@RequestBody Connectors connector, @CurrentUser UserInfo currentUser) {
        logger.debug("-Add  : {}", connector);
        connector.setInstId(currentUser.getInstId());
        if (StringUtils.isNotBlank(connector.getCredentials())) {
            connector.setCredentials(PasswordReciprocal.getInstance().encode(connector.getCredentials()));
        }
        // Cron 表达式验证，如果不为空，则必须是有效的 Cron 表达式
        if (StringUtils.isNotBlank(connector.getScheduler())
                && !CronExpression.isValidExpression(connector.getScheduler())) {
            return Message.failed("Cron 表达式无效");
        }
        if (connectorsService.insert(connector)) {
            return new Message<>(Message.SUCCESS);
        } else {
            return new Message<>(Message.FAIL);
        }
    }

    @PutMapping(value = {"/update"})
    public Message<Connectors> update(@RequestBody Connectors connector, @CurrentUser UserInfo currentUser) {
        logger.debug("-update  : {}", connector);
        connector.setInstId(currentUser.getInstId());
        connector.setCredentials(PasswordReciprocal.getInstance().encode(connector.getCredentials()));
        // Cron 表达式验证，如果不为空，则必须是有效的 Cron 表达式
        if (StringUtils.isNotBlank(connector.getScheduler())
                && !CronExpression.isValidExpression(connector.getScheduler())) {
            return Message.failed("Cron 表达式无效");
        }
        if (connectorsService.update(connector)) {
            return new Message<>(Message.SUCCESS);
        } else {
            return new Message<>(Message.FAIL);
        }
    }

    @DeleteMapping(value = {"/delete"})
    public Message<Connectors> delete(@RequestParam List<String> ids, @CurrentUser UserInfo currentUser) {
        logger.debug("-delete  ids : {} ", ids);
        if (connectorsService.deleteBatch(ids, currentUser.getInstId())) {
            return new Message<>(Message.SUCCESS);
        } else {
            return new Message<>(Message.FAIL);
        }
    }
}
