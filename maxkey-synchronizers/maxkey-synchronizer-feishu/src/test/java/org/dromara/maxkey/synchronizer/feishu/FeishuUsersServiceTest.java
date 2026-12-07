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


package org.dromara.maxkey.synchronizer.feishu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.dromara.maxkey.constants.ConstsStatus;
import org.dromara.maxkey.entity.SynchroRelated;
import org.dromara.maxkey.entity.Synchronizers;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.synchronizer.feishu.entity.FeishuUserStatus;
import org.dromara.maxkey.synchronizer.feishu.entity.FeishuUsers;
import org.junit.jupiter.api.Test;

class FeishuUsersServiceTest {

    @Test
    void mappedUserWithoutStatusIsInactive() {
        assertEquals(ConstsStatus.INACTIVE, mapUser(null).getStatus());
    }

    @Test
    void mappedActivatedUserIsActive() {
        assertEquals(ConstsStatus.ACTIVE, mapUser(status(true)).getStatus());
    }

    @Test
    void mappedUnactivatedUserIsInactive() {
        assertEquals(ConstsStatus.INACTIVE, mapUser(status(false)).getStatus());
    }

    @Test
    void defaultUserWithoutStatusRemainsInactive() {
        assertEquals(ConstsStatus.INACTIVE, buildUser(null).getStatus());
    }

    @Test
    void defaultActivatedUserRemainsActive() {
        assertEquals(ConstsStatus.ACTIVE, buildUser(status(true)).getStatus());
    }

    @Test
    void defaultUnactivatedUserRemainsInactive() {
        assertEquals(ConstsStatus.INACTIVE, buildUser(status(false)).getStatus());
    }

    private UserInfo mapUser(FeishuUserStatus status) {
        FeishuUsersService service = new FeishuUsersService() {
            @Override
            public Map<String, String> getFiledMap(Long jobId) {
                return Map.of("status", "status");
            }
        };
        service.setSynchronizer(synchronizer());
        return service.buildUserInfoByFieldMapper(user(status), new SynchroRelated());
    }

    private UserInfo buildUser(FeishuUserStatus status) {
        FeishuUsersService service = new FeishuUsersService();
        service.setSynchronizer(synchronizer());
        return service.buildUserInfo(user(status), new SynchroRelated());
    }

    private Synchronizers synchronizer() {
        Synchronizers synchronizer = new Synchronizers();
        synchronizer.setId("1");
        synchronizer.setInstId("test-institution");
        return synchronizer;
    }

    private FeishuUsers user(FeishuUserStatus status) {
        FeishuUsers user = new FeishuUsers();
        user.setOpen_id("ou_test");
        user.setUser_id("test-user");
        user.setStatus(status);
        return user;
    }

    private FeishuUserStatus status(boolean activated) {
        FeishuUserStatus status = new FeishuUserStatus();
        status.setIs_activated(activated);
        return status;
    }
}
