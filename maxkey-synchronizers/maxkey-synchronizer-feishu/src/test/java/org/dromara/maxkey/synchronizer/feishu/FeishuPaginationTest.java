/*
 * Copyright [2026] [MaxKey of copyright http://www.maxkey.top]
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.dromara.maxkey.entity.SocialsAssociate;
import org.dromara.maxkey.entity.SynchroAssociation;
import org.dromara.maxkey.entity.SynchroRelated;
import org.dromara.maxkey.entity.Synchronizers;
import org.dromara.maxkey.entity.idm.Organizations;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.OrganizationsService;
import org.dromara.maxkey.persistence.service.SocialsAssociatesService;
import org.dromara.maxkey.persistence.service.SynchroAssociationService;
import org.dromara.maxkey.persistence.service.SynchroRelatedService;
import org.dromara.maxkey.persistence.service.UserInfoService;
import org.dromara.maxkey.synchronizer.AbstractSynchronizerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FeishuPaginationTest {

    private static final String INST_ID = "test-institution";
    private static final String SYNC_ID = "1";
    private static final String ORG_CURSOR = "department+next/part%2B=cursor";
    private static final String USER_CURSOR = "user+next/part%2B=cursor";
    private static final Map<String, String> ORG_FIELDS = Map.of(
            "orgCode", "department_id", "orgName", "name", "fullName", "name",
            "parentId", "objectId", "parentName", "objectName", "sortIndex", "order");
    private static final Map<String, String> USER_FIELDS = Map.of(
            "username", "user_id", "displayName", "name", "status", "status",
            "departmentId", "objectId", "department", "objectName");

    private final Map<PageKey, String> responses = new ConcurrentHashMap<>();
    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private final List<String> httpErrors = new CopyOnWriteArrayList<>();
    private final Map<String, Organizations> organizationRows = new LinkedHashMap<>();
    private final Map<RelationKey, SynchroRelated> relationRows = new LinkedHashMap<>();
    private final List<SavedUser> userWrites = new ArrayList<>();
    private final List<String> socialIds = new ArrayList<>();
    private HttpServer server;
    private String originalDepartmentsUrl;
    private String originalRootUrl;
    private String originalUsersUrl;

    @BeforeEach
    void startServer() throws IOException {
        originalDepartmentsUrl = FeishuOrganizationService.DEPTS_URL;
        originalRootUrl = FeishuOrganizationService.ROOT_DEPT_URL;
        originalUsersUrl = FeishuUsersService.USERS_URL;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::respond);
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        FeishuOrganizationService.DEPTS_URL = baseUrl + "/departments/%s/children?page_size=50";
        FeishuOrganizationService.ROOT_DEPT_URL = baseUrl + "/departments/%s";
        FeishuUsersService.USERS_URL = baseUrl + "/users?department_id=%s&page_size=50";

        Organizations root = new Organizations();
        root.setId(Organizations.ROOT_ORG_ID);
        root.setOrgName("Company");
        root.setInstId(INST_ID);
        organizationRows.put(root.getId(), root);
        responses.put(new PageKey("/departments/0", ""),
                "{\"code\":0,\"data\":{\"department\":" + department("0", "0", "Company") + "}}");
    }

    @AfterEach
    void stopServer() {
        try {
            if (server != null) {
                server.stop(0);
            }
        } finally {
            FeishuOrganizationService.DEPTS_URL = originalDepartmentsUrl;
            FeishuOrganizationService.ROOT_DEPT_URL = originalRootUrl;
            FeishuUsersService.USERS_URL = originalUsersUrl;
        }
    }

    @Test
    void organizationSecondPageAndItsDescendantAreSynchronized() {
        page(children("0"), "", departments(1, 50, "0"), true, ORG_CURSOR);
        page(children("0"), ORG_CURSOR, departments(51, 51, "0"), false, "");
        for (int i = 1; i <= 50; i++) {
            page(children(departmentId(i)), "", "", false, "");
        }
        page(children(departmentId(51)), "", departments(52, 52, departmentId(51)), false, "");
        page(children(departmentId(52)), "", "", false, "");

        organizationService().sync();

        assertNoHttpErrors();
        assertEquals(52, organizationRows.size() - 1);
        Organizations secondPage = organizationForOrigin(departmentId(51));
        Organizations descendant = organizationForOrigin(departmentId(52));
        assertEquals(Organizations.ROOT_ORG_ID, secondPage.getParentId());
        assertEquals(secondPage.getId(), descendant.getParentId());
        assertEquals(List.of("", ORG_CURSOR), cursors(children("0"), null));
        assertEquals(List.of(""), cursors(children(departmentId(51)), null));
    }

    @Test
    void allFiftyOneUsersAndTheirRelationsAreSynchronized() {
        SynchroRelated department = seedDepartment(1);
        userPage(department.getOriginId(), "", users(1, 50), true, USER_CURSOR);
        userPage(department.getOriginId(), USER_CURSOR, users(51, 51), false, "");

        usersService().sync();

        assertNoHttpErrors();
        assertEquals(51, userWrites.size());
        assertEquals(IntStream.rangeClosed(1, 51).mapToObj(i -> "user-" + i).collect(Collectors.toSet()),
                userWrites.stream().map(SavedUser::username).collect(Collectors.toSet()));
        assertTrue(userWrites.stream().allMatch(user -> department.getObjectId().equals(user.departmentId())));
        assertEquals(51, relationRows.values().stream()
                .filter(row -> UserInfo.CLASS_TYPE.equals(row.getObjectType())).count());
        assertEquals(51, socialIds.size());
        assertEquals(List.of("", USER_CURSOR), cursors("/users", department.getOriginId()));
    }

    @Test
    void singleOrganizationPageStopsWithoutAnotherRequest() {
        page(children("0"), "", departments(1, 1, "0"), false, "");
        page(children(departmentId(1)), "", "", false, "");

        organizationService().sync();

        assertNoHttpErrors();
        assertEquals(1, organizationRows.size() - 1);
        assertEquals(List.of(""), cursors(children("0"), null));
        assertEquals(Organizations.ROOT_ORG_ID, organizationForOrigin(departmentId(1)).getParentId());
    }

    @Test
    void singleUserPageStopsWithoutAnotherRequest() {
        SynchroRelated department = seedDepartment(1);
        userPage(department.getOriginId(), "", users(1, 1), false, "");

        usersService().sync();

        assertNoHttpErrors();
        assertEquals(1, userWrites.size());
        assertEquals(List.of(""), cursors("/users", department.getOriginId()));
    }

    @Test
    void nextDepartmentStartsWithoutThePreviousCursor() {
        SynchroRelated first = seedDepartment(1);
        SynchroRelated second = seedDepartment(2);
        userPage(first.getOriginId(), "", users(1, 50), true, USER_CURSOR);
        userPage(first.getOriginId(), USER_CURSOR, users(51, 51), false, "");
        userPage(second.getOriginId(), "", users(52, 52), false, "");

        usersService().sync();

        assertNoHttpErrors();
        assertEquals(List.of(""), cursors("/users", second.getOriginId()));
        assertEquals(List.of(new SavedUser("user-52", second.getObjectId())),
                userWrites.stream().filter(user -> second.getObjectId().equals(user.departmentId())).toList());
    }

    private FeishuOrganizationService organizationService() {
        FeishuOrganizationService service = configure(new FeishuOrganizationService(), "2", ORG_FIELDS);
        service.setAccess_token("fixture-access-token");
        return service;
    }

    private FeishuUsersService usersService() {
        FeishuUsersService service = configure(new FeishuUsersService(), "1", USER_FIELDS);
        service.setAccess_token("fixture-access-token");
        return service;
    }

    private <T extends AbstractSynchronizerService> T configure(T service, String objectType,
            Map<String, String> fields) {
        Synchronizers synchronizer = new Synchronizers();
        synchronizer.setId(SYNC_ID);
        synchronizer.setInstId(INST_ID);
        synchronizer.setName("Fixture");
        service.setSynchronizer(synchronizer);
        service.setSynchroAssociationService(recordingProxy(SynchroAssociationService.class, (proxy, method, args) -> {
            if (!"findBySyncId".equals(method.getName())) {
                throw new AssertionError("Unexpected field mapping call: " + method);
            }
            assertEquals(Long.valueOf(SYNC_ID), args[0]);
            return fields.entrySet().stream().map(entry -> {
                SynchroAssociation field = new SynchroAssociation();
                field.setObjectType(objectType);
                field.setTargetField(entry.getKey());
                field.setSourceField(entry.getValue());
                return field;
            }).toList();
        }));
        service.setOrganizationsService(recordingProxy(OrganizationsService.class, (proxy, method, args) -> {
            if ("get".equals(method.getName())) {
                return organizationRows.get(args[0]);
            }
            if ("insert".equals(method.getName()) || "update".equals(method.getName())) {
                Organizations organization = (Organizations) args[0];
                assertNotNull(organization.getId());
                organizationRows.put(organization.getId(), organization);
                return writeResult(method.getReturnType());
            }
            throw new AssertionError("Unexpected organization call: " + method);
        }));
        service.setUserInfoService(recordingProxy(UserInfoService.class, (proxy, method, args) -> {
            if ("saveOrUpdate".equals(method.getName())) {
                UserInfo user = (UserInfo) args[0];
                userWrites.add(new SavedUser(user.getUsername(), user.getDepartmentId()));
                return null;
            }
            throw new AssertionError("Unexpected user call: " + method);
        }));
        service.setSynchroRelatedService(recordingProxy(SynchroRelatedService.class, (proxy, method, args) -> {
            Synchronizers scope = (Synchronizers) args[0];
            assertEquals(INST_ID, scope.getInstId());
            assertEquals(SYNC_ID, scope.getId());
            if ("findOrgs".equals(method.getName())) {
                return relationRows.values().stream()
                        .filter(row -> Organizations.CLASS_TYPE.equals(row.getObjectType())).toList();
            }
            if ("findByOriginId".equals(method.getName())) {
                return relationRows.get(new RelationKey(scope.getInstId(), scope.getId(),
                        (String) args[2], (String) args[1]));
            }
            if ("updateSynchroRelated".equals(method.getName())) {
                SynchroRelated row = (SynchroRelated) args[1];
                assertEquals(INST_ID, row.getInstId());
                assertEquals(SYNC_ID, row.getSyncId());
                SynchroRelated snapshot = new SynchroRelated(row.getObjectId(), row.getObjectName(),
                        row.getObjectDisplayName(), row.getObjectType(), row.getSyncId(), row.getSyncName(),
                        row.getOriginId(), row.getOriginName(), row.getOriginId2(), row.getOriginId3(), row.getInstId());
                relationRows.put(key(snapshot), snapshot);
                return null;
            }
            throw new AssertionError("Unexpected synchronization relation call: " + method);
        }));
        service.setSocialsAssociatesService(recordingProxy(SocialsAssociatesService.class, (proxy, method, args) -> {
            if ("findOne".equals(method.getName())) {
                return null;
            }
            if ("insert".equals(method.getName())) {
                SocialsAssociate association = (SocialsAssociate) args[0];
                assertEquals("feishu", association.getProvider());
                socialIds.add(association.getSocialUserId());
                return writeResult(method.getReturnType());
            }
            throw new AssertionError("Unexpected social association call: " + method);
        }));
        return service;
    }

    private static <T> T recordingProxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Object writeResult(Class<?> type) {
        if (type == boolean.class) {
            return true;
        }
        if (type == int.class) {
            return 1;
        }
        if (type == void.class) {
            return null;
        }
        throw new AssertionError("Unexpected persistence return type: " + type);
    }

    private SynchroRelated seedDepartment(int number) {
        SynchroRelated row = new SynchroRelated("local-" + number, "Department " + number, "Department " + number,
                Organizations.CLASS_TYPE, SYNC_ID, "Fixture", departmentId(number), "Department " + number,
                "code-" + number, "0", INST_ID);
        relationRows.put(key(row), row);
        return row;
    }

    private static RelationKey key(SynchroRelated row) {
        return new RelationKey(row.getInstId(), row.getSyncId(), row.getObjectType(), row.getOriginId());
    }

    private Organizations organizationForOrigin(String originId) {
        SynchroRelated relation = relationRows.get(new RelationKey(INST_ID, SYNC_ID,
                Organizations.CLASS_TYPE, originId));
        assertNotNull(relation);
        Organizations organization = organizationRows.get(relation.getObjectId());
        assertNotNull(organization);
        return organization;
    }

    private void userPage(String departmentId, String cursor, String items, boolean more, String next) {
        responses.put(new PageKey("/users?department_id=" + departmentId, cursor), pageBody(items, more, next));
    }

    private void page(String path, String cursor, String items, boolean more, String next) {
        responses.put(new PageKey(path, cursor), pageBody(items, more, next));
    }

    private static String pageBody(String items, boolean more, String next) {
        return "{\"code\":0,\"data\":{\"items\":[" + items + "],\"has_more\":" + more
                + ",\"page_token\":\"" + next + "\"}}";
    }

    private static String departmentId(int number) {
        return "od-" + String.format("%032x", number);
    }

    private static String children(String departmentId) {
        return "/departments/" + departmentId + "/children";
    }

    private static String department(String id, String parentId, String name) {
        return "{\"department_id\":\"code-" + id + "\",\"open_department_id\":\"" + id
                + "\",\"parent_department_id\":\"" + parentId + "\",\"name\":\"" + name + "\",\"order\":\"1\"}";
    }

    private static String departments(int first, int last, String parentId) {
        return IntStream.rangeClosed(first, last)
                .mapToObj(i -> department(departmentId(i), parentId, "Department " + i))
                .collect(Collectors.joining(","));
    }

    private static String users(int first, int last) {
        return IntStream.rangeClosed(first, last).mapToObj(i -> {
            String suffix = String.format("%032x", i);
            return "{\"user_id\":\"user-" + i + "\",\"open_id\":\"ou_" + suffix
                    + "\",\"union_id\":\"on_" + suffix + "\",\"name\":\"User " + i
                    + "\",\"status\":{\"is_activated\":true}}";
        }).collect(Collectors.joining(","));
    }

    private void respond(HttpExchange exchange) throws IOException {
        Map<String, String> query = new HashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery != null) {
            for (String pair : rawQuery.split("&")) {
                String[] parts = pair.split("=", 2);
                query.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(parts.length == 2 ? parts[1] : "", StandardCharsets.UTF_8));
            }
        }
        Call call = new Call(exchange.getRequestURI().getPath(), Map.copyOf(query));
        calls.add(call);
        String path = call.path();
        if ("/users".equals(path)) {
            path += "?department_id=" + query.get("department_id");
        }
        String response = responses.get(new PageKey(path, query.getOrDefault("page_token", "")));
        if (response == null) {
            httpErrors.add("Unexpected request: " + exchange.getRequestURI());
            response = "{\"code\":40012,\"data\":{\"items\":[],\"has_more\":false}}";
        }
        if ((call.path().endsWith("/children") || "/users".equals(call.path()))
                && !"50".equals(query.get("page_size"))) {
            httpErrors.add("Page size changed: " + exchange.getRequestURI());
        }
        byte[] body = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, body.length);
        try (var output = exchange.getResponseBody()) {
            output.write(body);
        } finally {
            exchange.close();
        }
    }

    private List<String> cursors(String path, String departmentId) {
        return calls.stream().filter(call -> path.equals(call.path()))
                .filter(call -> departmentId == null || departmentId.equals(call.query().get("department_id")))
                .map(call -> call.query().getOrDefault("page_token", "")).toList();
    }

    private void assertNoHttpErrors() {
        assertTrue(httpErrors.isEmpty(), httpErrors::toString);
    }

    private record PageKey(String path, String cursor) {}
    private record RelationKey(String institution, String synchronizer, String type, String origin) {}
    private record SavedUser(String username, String departmentId) {}
    private record Call(String path, Map<String, String> query) {}
}
