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

import static org.dromara.maxkey.synchronizer.utils.FieldUtil.getFieldValue;
import static org.dromara.maxkey.synchronizer.utils.FieldUtil.hasField;
import static org.dromara.maxkey.synchronizer.utils.FieldUtil.setFieldValue;

import java.lang.reflect.InvocationTargetException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.dromara.maxkey.constants.ConstsStatus;
import org.dromara.maxkey.entity.SynchroAssociation;
import org.dromara.maxkey.entity.SynchroRelated;
import org.dromara.maxkey.entity.idm.Organizations;
import org.dromara.maxkey.http.HttpRequestAdapter;
import org.dromara.maxkey.synchronizer.AbstractSynchronizerService;
import org.dromara.maxkey.synchronizer.ISynchronizerService;
import org.dromara.maxkey.synchronizer.feishu.entity.FeishuDepts;
import org.dromara.maxkey.synchronizer.feishu.entity.FeishuDeptsResponse;
import org.dromara.maxkey.util.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class FeishuOrganizationService extends AbstractSynchronizerService implements ISynchronizerService {
    static final Logger _logger = LoggerFactory.getLogger(FeishuOrganizationService.class);

    private static final Integer ORG_TYPE = 2;

    static final String ROOT_DEPT_ID = "0";

    static String DEPTS_URL = "https://open.feishu.cn/open-apis/contact/v3/departments/%s/children?page_size=50";

    static String ROOT_DEPT_URL = "https://open.feishu.cn/open-apis/contact/v3/departments/%s";

    String access_token;

    @Override
    public void sync() {
        _logger.info("Sync Feishu Organizations ...");
        try {
            processRootDept();

            LinkedBlockingQueue<String> deptsQueue = new LinkedBlockingQueue<String>();
            // 根放入到队列中
            deptsQueue.add(ROOT_DEPT_ID);

            while (deptsQueue.element() != null) {
                // 处理队列中的一条数据
                processDeptsByParent(deptsQueue, deptsQueue.poll());
            }
            _logger.debug("Sync Department successful .");
        } catch (Exception e) {
            _logger.error("Exception : ", e);
        }
    }

    public void processRootDept() {
        // root
        FeishuDeptsResponse rspRoot = requestDepartment(ROOT_DEPT_URL, ROOT_DEPT_ID);
        Organizations rootOrganization = organizationsService.get(Organizations.ROOT_ORG_ID);
        SynchroRelated rootSynchroRelated =
                buildSynchroRelated(rootOrganization, rspRoot.getData().getDepartment());

        synchroRelatedService.updateSynchroRelated(this.synchronizer, rootSynchroRelated, Organizations.CLASS_TYPE);
    }

    public void processDeptsByParent(LinkedBlockingQueue<String> deptsQueue, String deptId) {
        String pageToken = null;
        while (true) {
            FeishuDeptsResponse deptsResp = requestDepartmentList(deptId, pageToken);
            // 无返回数据,或者返回code不为 0，无用部门列表返回数据
            if (deptsResp == null
                    || deptsResp.getCode() != 0
                    || deptsResp.getData() == null
                    || CollectionUtils.isEmpty(deptsResp.getData().getItems())) {
                break;
            }
            for (FeishuDepts dept : deptsResp.getData().getItems()) {
                processDept(deptsQueue, dept);
            }
            // 有分页token，无分页，终止
            if (deptsResp.getData().isHas_more()) {
                pageToken = deptsResp.getData().getPage_token();
            } else {
                break;
            }
        }
    }

    public void processDept(LinkedBlockingQueue<String> deptsQueue, FeishuDepts dept) {
        _logger.debug(
                "dept : id {} , Parent {} , Name {} , od {}",
                dept.getDepartment_id(),
                dept.getParent_department_id(),
                dept.getName(),
                dept.getOpen_department_id());
        deptsQueue.add(dept.getOpen_department_id());
        // synchro Related
        SynchroRelated synchroRelated = synchroRelatedService.findByOriginId(
                this.synchronizer, dept.getOpen_department_id(), Organizations.CLASS_TYPE);
        // Parent
        SynchroRelated synchroRelatedParent = synchroRelatedService.findByOriginId(
                this.synchronizer, dept.getParent_department_id(), Organizations.CLASS_TYPE);
        Organizations organization = buildOrganizationByFieldMap(dept, synchroRelatedParent);
        if (synchroRelated == null) {
            organization.setId(organization.generateId());
            organizationsService.insert(organization);
            _logger.debug("Organizations : {}", organization);
            synchroRelated = buildSynchroRelated(organization, dept);

        } else {
            organization.setId(synchroRelated.getObjectId());
            organizationsService.update(organization);
        }

        synchroRelatedService.updateSynchroRelated(this.synchronizer, synchroRelated, Organizations.CLASS_TYPE);
    }

    private FeishuDeptsResponse requestDepartmentList(String deptId, String pageToken) {
        HttpRequestAdapter request = new HttpRequestAdapter();
        StringBuilder url = new StringBuilder(String.format(DEPTS_URL, deptId));
        if (StringUtils.isNotBlank(pageToken)) {
            url.append("&page_token=").append(URLEncoder.encode(pageToken, StandardCharsets.UTF_8));
        }
        request.addHeaderAuthorizationBearer(access_token);
        String responseBody = request.get(url.toString(), null);
        FeishuDeptsResponse deptsResp = JsonUtils.stringToObject(responseBody, FeishuDeptsResponse.class);
        _logger.trace("response : {}", responseBody);
        return deptsResp;
    }

    public FeishuDeptsResponse requestDepartment(String url, String deptId) {
        HttpRequestAdapter request = new HttpRequestAdapter();
        request.addHeaderAuthorizationBearer(access_token);
        String responseBody = request.get(String.format(url, deptId), null);
        FeishuDeptsResponse deptsResponse = JsonUtils.stringToObject(responseBody, FeishuDeptsResponse.class);

        _logger.trace("response : {}", responseBody);

        return deptsResponse;
    }

    public SynchroRelated buildSynchroRelated(Organizations org, FeishuDepts dept) {
        return new SynchroRelated(
                org.getId(),
                org.getOrgName(),
                org.getOrgName(),
                Organizations.CLASS_TYPE,
                synchronizer.getId(),
                synchronizer.getName(),
                dept.getOpen_department_id(),
                dept.getName(),
                dept.getDepartment_id(),
                dept.getParent_department_id(),
                synchronizer.getInstId());
    }

    public Organizations buildOrganization(FeishuDepts dept, SynchroRelated synchroRelatedParent) {

        Organizations org = new Organizations();
        org.setOrgCode(dept.getDepartment_id() + "");
        org.setOrgName(dept.getName());
        org.setFullName(dept.getName());
        org.setParentId(synchroRelatedParent.getObjectId());
        org.setParentName(synchroRelatedParent.getObjectName());
        org.setSortIndex(Integer.parseInt(dept.getOrder()));
        org.setInstId(this.synchronizer.getInstId());
        org.setStatus(ConstsStatus.ACTIVE);
        org.setDescription("Feishu");
        return org;
    }

    public Organizations buildOrganizationByFieldMap(FeishuDepts dept, SynchroRelated synchroRelatedParent) {
        Map<String, String> fieldMap = getFiledMap(Long.parseLong(synchronizer.getId()));
        Organizations org = new Organizations();
        for (Map.Entry<String, String> entry : fieldMap.entrySet()) {
            String orgProperty = entry.getKey();
            String sourceProperty = entry.getValue();
            try {
                Object sourceValue = null;

                if (hasField(dept.getClass(), sourceProperty)) {
                    sourceValue = getFieldValue(dept, sourceProperty);
                } else if (synchroRelatedParent != null && hasField(SynchroRelated.class, sourceProperty)) {
                    sourceValue = getFieldValue(synchroRelatedParent, sourceProperty);
                }
                if (sourceValue != null) {
                    setFieldValue(org, orgProperty, sourceValue);
                }
            } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException e) {
                e.printStackTrace();
            }
        }

        // 额外处理特定逻辑:意味着这些属性不能出现在属性映射表中
        try {
            /*if (synchroRelatedParent != null) {
                setFieldValue(org, "parentId", synchroRelatedParent.getObjectId());
                setFieldValue(org, "parentName", synchroRelatedParent.getObjectName());
            }*/
            setFieldValue(org, "instId", this.synchronizer.getInstId());
            setFieldValue(org, "status", ConstsStatus.ACTIVE);
            setFieldValue(org, "description", "Feishu");
            org.setType("department");
        } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException e) {
            e.printStackTrace();
        }
        return org;
    }

    public Map<String, String> getFiledMap(Long jobId) {
        // key是maxkey的属性，value是其他应用的属性
        Map<String, String> filedMap = new HashMap<>();
        // 根据job id查询属性映射表
        List<SynchroAssociation> syncJobConfigFieldList = synchroAssociationService.findBySyncId(jobId);
        // 获取组织属性映射
        for (SynchroAssociation element : syncJobConfigFieldList) {
            if (Integer.parseInt(element.getObjectType()) == ORG_TYPE.intValue()) {
                filedMap.put(element.getTargetField(), element.getSourceField());
            }
        }
        return filedMap;
    }

    public String getAccess_token() {
        return access_token;
    }

    public void setAccess_token(String access_token) {
        this.access_token = access_token;
    }
}
