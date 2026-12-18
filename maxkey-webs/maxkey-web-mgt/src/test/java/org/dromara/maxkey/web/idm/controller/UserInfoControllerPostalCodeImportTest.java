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
import org.apache.poi.ss.usermodel.CellType;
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

class UserInfoControllerPostalCodeImportTest {

    private final UserInfoController controller = new UserInfoController();
    private final UserInfo currentUser = new UserInfo();
    private List<UserInfo> insertedUsers;

    @BeforeEach
    void setUp() {
        currentUser.setInstId("test-institution");
        insertedUsers = List.of();
        controller.userInfoService = (UserInfoService) Proxy.newProxyInstance(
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

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void importPreservesDisplayedLeadingZeroesInPostalCodes(String extension) throws Exception {
        byte[] content;
        try (Workbook workbook = workbook(extension); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Row row = userRow(workbook);
            setNumericPostalCodes(row, "00000");
            workbook.write(output);
            content = output.toByteArray();
        }
        ExcelImport input = new ExcelImport();
        input.setExcelFile(new MockMultipartFile("excelFile", "users." + extension,
                "application/octet-stream", content));

        Message<?> result = controller.importingUsers(input, currentUser);

        assertEquals(Message.SUCCESS, result.getCode());
        assertEquals(1, insertedUsers.size());
        assertPostalCodes(insertedUsers.get(0), "00501", "00901");
        assertOtherFields(insertedUsers.get(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void importPreservesCachedStringFormulaPostalCodes(String extension) throws Exception {
        byte[] content;
        try (Workbook workbook = workbook(extension); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Row row = userRow(workbook);
            row.createCell(28).setCellFormula("TEXT(501,\"00000\")");
            row.getCell(28).setCellValue("00501");
            row.createCell(43).setCellFormula("TEXT(901,\"00000\")");
            row.getCell(43).setCellValue("00901");
            assertEquals(CellType.FORMULA, row.getCell(28).getCellType());
            assertEquals(CellType.STRING, row.getCell(28).getCachedFormulaResultType());
            assertEquals(CellType.FORMULA, row.getCell(43).getCellType());
            assertEquals(CellType.STRING, row.getCell(43).getCachedFormulaResultType());
            workbook.write(output);
            content = output.toByteArray();
        }
        ExcelImport input = new ExcelImport();
        input.setExcelFile(new MockMultipartFile("excelFile", "users." + extension,
                "application/octet-stream", content));

        Message<?> result = controller.importingUsers(input, currentUser);

        assertEquals(Message.SUCCESS, result.getCode());
        assertEquals(1, insertedUsers.size());
        assertPostalCodes(insertedUsers.get(0), "00501", "00901");
        assertOtherFields(insertedUsers.get(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void generalNumericPostalCodesAreNotArtificiallyPadded(String extension) throws Exception {
        try (Workbook workbook = workbook(extension)) {
            Row row = userRow(workbook);
            setNumericPostalCodes(row, "General");

            UserInfo user = controller.buildUserFromSheetRow(row, currentUser);

            assertPostalCodes(user, "501", "901");
            assertOtherFields(user);
        }
    }

    @ParameterizedTest
    @CsvSource({"xls,text", "xlsx,text", "xls,blank", "xlsx,blank", "xls,missing", "xlsx,missing"})
    void preservesExistingTextAndEmptyPostalCodes(String extension, String kind) throws Exception {
        try (Workbook workbook = workbook(extension)) {
            Row row = userRow(workbook);
            if ("text".equals(kind)) {
                row.createCell(28).setCellValue(" 00501 ");
                row.createCell(43).setCellValue(" 00901 ");
            } else if ("blank".equals(kind)) {
                row.createCell(28);
                row.createCell(43);
            }

            UserInfo user = controller.buildUserFromSheetRow(row, currentUser);

            assertPostalCodes(user, "text".equals(kind) ? "00501" : "", "text".equals(kind) ? "00901" : "");
            assertOtherFields(user);
        }
    }

    private Workbook workbook(String extension) {
        return "xls".equals(extension) ? new HSSFWorkbook() : new XSSFWorkbook();
    }

    private Row userRow(Workbook workbook) {
        Row row = workbook.createSheet().createRow(3);
        row.createCell(0).setCellValue("postal-import-user");
        row.createCell(1).setCellValue("test-only-password");
        row.createCell(2).setCellValue("Postal Import User");
        row.createCell(7).setCellValue(1);
        CellStyle genderStyle = workbook.createCellStyle();
        genderStyle.setDataFormat(workbook.createDataFormat().getFormat("0.00"));
        row.getCell(7).setCellStyle(genderStyle);
        row.createCell(9).setCellValue("Asia/Shanghai");
        row.createCell(22).setCellValue(new GregorianCalendar(2026, Calendar.DECEMBER, 14).getTime());
        CellStyle dateStyle = workbook.createCellStyle();
        dateStyle.setDataFormat(workbook.createDataFormat().getFormat("m/d/yy"));
        row.getCell(22).setCellStyle(dateStyle);
        row.createCell(24).setCellValue("USA");
        row.createCell(26).setCellValue("Work City");
        row.createCell(27).setCellValue("1 Work Street");
        row.createCell(39).setCellValue("USA");
        return row;
    }

    private void setNumericPostalCodes(Row row, String format) {
        CellStyle style = row.getSheet().getWorkbook().createCellStyle();
        style.setDataFormat(row.getSheet().getWorkbook().createDataFormat().getFormat(format));
        row.createCell(28).setCellValue(501);
        row.getCell(28).setCellStyle(style);
        row.createCell(43).setCellValue(901);
        row.getCell(43).setCellStyle(style);
    }

    private void assertPostalCodes(UserInfo user, String work, String home) {
        assertAll(
                () -> assertEquals(work, user.getWorkPostalCode(), "work postal code"),
                () -> assertEquals(home, user.getHomePostalCode(), "home postal code"));
    }

    private void assertOtherFields(UserInfo user) {
        assertAll(
                () -> assertEquals("postal-import-user", user.getUsername()),
                () -> assertEquals("Asia/Shanghai", user.getTimeZone()),
                () -> assertEquals("Work City", user.getWorkLocality()),
                () -> assertEquals("1 Work Street", user.getWorkStreetAddress()),
                () -> assertEquals(1, user.getGender()),
                () -> assertEquals("2026-12-14", user.getEntryDate()),
                () -> assertEquals("test-institution", user.getInstId()));
    }
}
