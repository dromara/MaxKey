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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.dromara.maxkey.entity.ExcelImport;
import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.UserInfoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

class UserInfoControllerImportTest {

    private final UserInfoController controller = new UserInfoController();
    private final RecordingUserInfoService service = new RecordingUserInfoService();
    private final UserInfo currentUser = new UserInfo();

    @BeforeEach
    void setUp() {
        controller.userInfoService = service.proxy;
        currentUser.setInstId("test-institution");
    }

    @ParameterizedTest
    @CsvSource({"Shanghai,100 Century Avenue", "'',100 Century Avenue", "Shanghai,''", "'',''"})
    void rowPreservesTimeZoneAndSeparatesWorkCityFromStreet(String city, String street) throws Exception {
        try (Workbook workbook = new HSSFWorkbook()) {
            Row row = workbook.createSheet().createRow(3);
            populateUser(row, "import-user", city, street);

            UserInfo user = controller.buildUserFromSheetRow(row, currentUser);

            assertWorkAddress(user, city, street);
            assertUnrelatedFields(user);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void importPassesCorrectWorkAddressToBatchInsert(String extension) throws Exception {
        byte[] content;
        try (Workbook workbook = "xls".equals(extension) ? new HSSFWorkbook() : new XSSFWorkbook();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet();
            sheet.createRow(3).createCell(0).setCellStyle(workbook.createCellStyle());
            populateUser(sheet.createRow(4), "import-user", "Shanghai", "100 Century Avenue");
            workbook.write(output);
            content = output.toByteArray();
        }
        ExcelImport excelImport = new ExcelImport();
        excelImport.setExcelFile(new MockMultipartFile("excelFile", "users." + extension,
                "application/octet-stream", content));

        Message<?> result = controller.importingUsers(excelImport, currentUser);

        assertEquals(Message.SUCCESS, result.getCode());
        assertEquals(1, service.insertedUsers.size());
        UserInfo insertedUser = service.insertedUsers.get(0);
        assertWorkAddress(insertedUser, "Shanghai", "100 Century Avenue");
        assertUnrelatedFields(insertedUser);
    }

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void importRecognizesFormattedDatesAndPreservesText(String extension) throws Exception {
        byte[] content;
        try (Workbook workbook = "xls".equals(extension) ? new HSSFWorkbook() : new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Row row = workbook.createSheet().createRow(3);
            populateUser(row, "date-import-user", "Shanghai", "100 Century Avenue");
            row.createCell(22).setCellValue(new GregorianCalendar(2026, Calendar.DECEMBER, 14));
            CellStyle date = workbook.createCellStyle();
            date.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
            row.getCell(22).setCellStyle(date);
            row.createCell(23).setCellValue("2027-01-15");
            row.createCell(34).setCellValue(new GregorianCalendar(2000, Calendar.FEBRUARY, 29));
            row.getCell(34).setCellStyle(date);
            row.createCell(36).setCellValue(new GregorianCalendar(2020, Calendar.JULY, 1));
            CellStyle alternate = workbook.createCellStyle();
            alternate.setDataFormat(workbook.createDataFormat().getFormat("dd-mmm-yy"));
            row.getCell(36).setCellStyle(alternate);
            workbook.write(output);
            content = output.toByteArray();
        }
        ExcelImport input = new ExcelImport();
        input.setExcelFile(new MockMultipartFile("excelFile", "users." + extension,
                "application/octet-stream", content));

        Message<?> result = controller.importingUsers(input, currentUser);

        assertEquals(Message.SUCCESS, result.getCode());
        assertEquals(1, service.insertedUsers.size());
        UserInfo imported = service.insertedUsers.get(0);
        assertAll(
                () -> assertEquals("2026-12-14", imported.getEntryDate()),
                () -> assertEquals("2027-01-15", imported.getQuitDate()),
                () -> assertEquals("2000-02-29", imported.getBirthDate()),
                () -> assertEquals("2020-07-01", imported.getStartWorkDate()));
    }

    private void populateUser(Row row, String username, String city, String street) {
        row.createCell(0).setCellValue(username);
        row.createCell(1).setCellValue("test-only-password");
        row.createCell(2).setCellValue("Import User");
        row.createCell(9).setCellValue("Asia/Shanghai");
        row.createCell(24).setCellValue("CHN");
        row.createCell(25).setCellValue("Shanghai Region");
        row.createCell(26).setCellValue(city);
        row.createCell(27).setCellValue(street);
        row.createCell(28).setCellValue("200120");
        row.createCell(39).setCellValue("USA");
        row.createCell(40).setCellValue("California");
        row.createCell(41).setCellValue("San Francisco");
        row.createCell(42).setCellValue("1 Market Street");
        row.createCell(43).setCellValue("94105");
    }

    private void assertWorkAddress(UserInfo user, String city, String street) {
        assertAll(
                () -> assertEquals("Asia/Shanghai", user.getTimeZone(), "time zone"),
                () -> assertEquals(city, user.getWorkLocality(), "work city"),
                () -> assertEquals(street, user.getWorkStreetAddress(), "work street"));
    }

    private void assertUnrelatedFields(UserInfo user) {
        assertAll(
                () -> assertEquals("CHN", user.getWorkCountry()),
                () -> assertEquals("Shanghai Region", user.getWorkRegion()),
                () -> assertEquals("200120", user.getWorkPostalCode()),
                () -> assertEquals("USA", user.getHomeCountry()),
                () -> assertEquals("California", user.getHomeRegion()),
                () -> assertEquals("San Francisco", user.getHomeLocality()),
                () -> assertEquals("1 Market Street", user.getHomeStreetAddress()),
                () -> assertEquals("94105", user.getHomePostalCode()),
                () -> assertEquals("test-institution", user.getInstId()));
    }

    private static class RecordingUserInfoService {
        private List<UserInfo> insertedUsers = List.of();
        private final UserInfoService proxy = (UserInfoService) Proxy.newProxyInstance(
                UserInfoService.class.getClassLoader(), new Class<?>[] {UserInfoService.class},
                (instance, method, arguments) -> {
                    if ("passwordEncoder".equals(method.getName())) {
                        return null;
                    }
                    if ("insertBatch".equals(method.getName())) {
                        insertedUsers = new ArrayList<>();
                        for (Object user : (List<?>) arguments[0]) {
                            insertedUsers.add((UserInfo) user);
                        }
                        return true;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }
}
