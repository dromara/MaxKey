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

package org.dromara.maxkey.web.idm.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.dromara.maxkey.entity.idm.Organizations;
import org.dromara.maxkey.persistence.mapper.OrganizationsMapper;
import org.dromara.maxkey.persistence.service.impl.OrganizationsServiceImpl;
import org.junit.jupiter.api.Test;

class OrganizationsPathRebuildTest {
    @Test
    void persistsARebuiltCodePathWhenTheNamePathAlreadyMatches() {
        var root = organization("company", "Company", "-1", "/company/", "/Company/");
        var child = organization("team", "Team", "company", "/legacy/team/", "/Company/Team/");

        assertEquals(List.of(new RebuiltPath("team", "/company/team/", "/Company/Team/")), rebuild(root, child));
    }

    @Test
    void stillPersistsNameChangesAndSkipsAnUnchangedRoot() {
        var root = organization("company", "Company", "-1", "/company/", "/Company/");
        var child = organization("team", "Team", "company", "/company/team/", "/Company/Old/");

        assertEquals(List.of(new RebuiltPath("team", "/company/team/", "/Company/Team/")), rebuild(root, child));
    }

    private static List<RebuiltPath> rebuild(Organizations root, Organizations child) {
        List<RebuiltPath> written = new ArrayList<>();
        OrganizationsServiceImpl service = new OrganizationsServiceImpl();
        service.setMapper((OrganizationsMapper) Proxy.newProxyInstance(
                OrganizationsMapper.class.getClassLoader(), new Class<?>[] {OrganizationsMapper.class},
                (proxy, method, args) -> {
                    if ("find".equals(method.getName())) {
                        return List.of(root, child);
                    }
                    if (!"updateNamePath".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    var row = (Organizations) args[0];
                    written.add(new RebuiltPath(row.getId(), row.getCodePath(), row.getNamePath()));
                    return true;
                }));
        service.reorgNamePath("sample");
        return written;
    }

    private static Organizations organization(String id, String name, String parent, String codePath, String namePath) {
        Organizations org = new Organizations();
        org.setId(id);
        org.setOrgName(name);
        org.setParentId(parent);
        org.setInstId("sample");
        org.setCodePath(codePath);
        org.setNamePath(namePath);
        return org;
    }

    private record RebuiltPath(String id, String codePath, String namePath) {
    }
}
