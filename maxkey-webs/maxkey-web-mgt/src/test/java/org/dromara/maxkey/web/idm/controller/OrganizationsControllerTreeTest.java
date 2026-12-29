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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.TreeAttributes;
import org.dromara.maxkey.entity.idm.Organizations;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.OrganizationsService;
import org.junit.jupiter.api.Test;

class OrganizationsControllerTreeTest {
    private static final String INSTITUTION = "institution";

    @Test
    void displaysRootWithInstitutionAsParent() {
        var root = organization("company", INSTITUTION);
        var child = organization("team", root.getId());

        TreeAttributes tree = tree(List.of(child, root));

        assertNotNull(tree.getRootNode(), "the organization tree must expose the company as its root");
        assertEquals(root.getId(), tree.getRootNode().getKey());
        assertTrue(tree.getRootNode().isExpanded());
        assertFalse(tree.getRootNode().getIsLeaf());
        assertEquals(2, tree.getNodeCount());
        assertEquals(root.getId(), tree.getNodes().get(0).getParentKey());
    }

    @Test
    void keepsExistingRootWhenAChildReferencesTheInstitution() {
        var root = organization(INSTITUTION, "0");
        var child = organization("team", INSTITUTION);

        TreeAttributes tree = tree(List.of(root, child));

        assertEquals(root.getId(), tree.getRootNode().getKey());
        assertTrue(tree.getNodes().get(1).getIsLeaf());
    }

    @Test
    void doesNotSelectAnArbitraryRootFromMultipleCandidates() {
        TreeAttributes tree = tree(List.of(organization("company-a", INSTITUTION),
                organization("company-b", INSTITUTION)));

        assertNull(tree.getRootNode());
        assertEquals(2, tree.getNodeCount());
    }

    private static TreeAttributes tree(List<Organizations> organizations) {
        OrganizationsController controller = new OrganizationsController();
        controller.organizationsService = (OrganizationsService) Proxy.newProxyInstance(
                OrganizationsService.class.getClassLoader(), new Class<?>[] {OrganizationsService.class},
                (proxy, method, args) -> {
                    if (!"query".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return organizations;
                });
        UserInfo user = new UserInfo();
        user.setInstId(INSTITUTION);
        Message<?> result = controller.tree(new Organizations(), user);
        assertEquals(Message.SUCCESS, result.getCode());
        return (TreeAttributes) result.getData();
    }

    private static Organizations organization(String id, String parentId) {
        Organizations org = new Organizations();
        org.setId(id);
        org.setOrgName(id);
        org.setParentId(parentId);
        org.setInstId(INSTITUTION);
        return org;
    }
}
