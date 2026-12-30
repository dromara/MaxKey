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
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.dromara.maxkey.entity.ExcelImport;
import org.dromara.maxkey.entity.Message;
import org.dromara.maxkey.entity.idm.Organizations;
import org.dromara.maxkey.entity.idm.UserInfo;
import org.dromara.maxkey.persistence.service.OrganizationsService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

class OrganizationsControllerImportTest {

    @ParameterizedTest
    @ValueSource(strings = {"xls", "xlsx"})
    void importKeepsCityAndAddressSeparate(String extension) throws Exception {
        List<Organizations> inserted = new ArrayList<>();
        OrganizationsController controller = new OrganizationsController();
        controller.organizationsService = (OrganizationsService) Proxy.newProxyInstance(
                OrganizationsService.class.getClassLoader(), new Class<?>[] {OrganizationsService.class},
                (proxy, method, args) -> {
                    if (!"insertBatch".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    for (Object value : (List<?>) args[0]) {
                        inserted.add((Organizations) value);
                    }
                    return true;
                });
        UserInfo current = new UserInfo();
        current.setInstId("sample");
        ExcelImport input = new ExcelImport();
        try (Workbook book = "xls".equals(extension) ? new HSSFWorkbook() : new XSSFWorkbook();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = book.createSheet();
            sheet.createRow(3).createCell(2).setCellStyle(book.createCellStyle());
            for (int index = 0; index < 3; index++) {
                Row row = sheet.createRow(index + 4);
                row.createCell(2).setCellValue("org-" + index);
                row.createCell(3).setCellValue("Office " + index);
                row.createCell(16).setCellValue("Region");
                if (index != 2) {
                    row.createCell(17).setCellValue("Shanghai");
                }
                if (index != 1) {
                    row.createCell(18).setCellValue("100 Century Avenue");
                }
                row.createCell(19).setCellValue("200120");
            }
            book.write(output);
            input.setExcelFile(new MockMultipartFile("excelFile", "orgs." + extension,
                    "application/octet-stream", output.toByteArray()));
        }

        assertEquals(Message.SUCCESS, controller.importingOrganizations(input, current).getCode());
        assertEquals(3, inserted.size());
        for (Organizations org : inserted) {
            assertAll(
                    () -> assertEquals("org-2".equals(org.getId()) ? "" : "Shanghai", org.getLocality()),
                    () -> assertEquals("org-1".equals(org.getId()) ? "" : "100 Century Avenue", org.getAddress()),
                    () -> assertNull(org.getStreet()),
                    () -> assertEquals("Region", org.getRegion()),
                    () -> assertEquals("200120", org.getPostalCode()),
                    () -> assertEquals("sample", org.getInstId()));
        }
    }
}
