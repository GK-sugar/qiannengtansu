package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 企业 / 第三方核查机构注册：公开申请 → 省级初审 → 国家终审 → 自动开通账号。
 * 省级、国家级监管账号由平台统一维护，注册入口直接拒绝。
 */
@Slf4j
@Service
public class RegisterService {

    public static final String PENDING_PROVINCE = "PENDING_PROVINCE";
    public static final String PENDING_NATIONAL = "PENDING_NATIONAL";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    private static final String ORG_ENTERPRISE = "ENTERPRISE";
    private static final String ORG_AGENCY = "AGENCY";
    private static final Set<String> RESERVED_USERNAMES =
            Set.of("admin", "superadmin", "gov", "gov2", "national", "agency", "enterprise", "root", "system");
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{3,31}$");
    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");

    private static final String COLUMNS = """
            id, apply_no AS applyNo, org_type AS orgType, org_name AS orgName, short_name AS shortName,
            org_code AS orgCode, legal_person AS legalPerson, contact_name AS contactName,
            contact_phone AS contactPhone, email, province, city, district, address,
            industry_type AS industryType, industry_code AS industryCode,
            license_file_id AS licenseFileId, username, real_name AS realName, status,
            province_opinion AS provinceOpinion, province_by_name AS provinceByName,
            province_time AS provinceTime, national_opinion AS nationalOpinion,
            national_by_name AS nationalByName, national_time AS nationalTime,
            org_id AS orgId, user_id AS userId, hash_chain_seq AS hashChainSeq,
            create_time AS createTime, update_time AS updateTime
            """;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final HashChainService hashChain;

    public RegisterService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, HashChainService hashChain) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.hashChain = hashChain;
    }

    public record ApplyForm(String orgType, String orgName, String shortName, String orgCode,
                            String legalPerson, String contactName, String contactPhone, String email,
                            String province, String city, String district, String address,
                            String industryType, String industryCode, Long licenseFileId,
                            String username, String password, String realName) {}

    /** 提交注册申请：仅接受 ENTERPRISE / AGENCY，密码立即 BCrypt，落库后写入哈希链 */
    public Map<String, Object> submit(ApplyForm f) {
        if (f == null) {
            throw new BizException("注册信息不能为空");
        }
        String orgType = upper(f.orgType());
        if ("GOV".equals(orgType) || "NATIONAL".equals(orgType) || "ADMIN".equals(orgType)) {
            throw new BizException("省级、国家级监管账号由平台统一开通，不开放注册");
        }
        if (!ORG_ENTERPRISE.equals(orgType) && !ORG_AGENCY.equals(orgType)) {
            throw new BizException("注册类型仅支持企业或第三方核查机构");
        }
        String orgName = required(f.orgName(), "机构全称不能为空");
        String contactName = required(f.contactName(), "联系人不能为空");
        String phone = required(f.contactPhone(), "联系电话不能为空");
        if (!PHONE.matcher(phone).matches()) {
            throw new BizException("联系电话格式不正确");
        }
        String username = required(f.username(), "登录账号不能为空");
        if (!USERNAME.matcher(username).matches()) {
            throw new BizException("登录账号需以字母开头，4-32 位字母、数字或下划线");
        }
        if (RESERVED_USERNAMES.contains(username.toLowerCase(Locale.ROOT))) {
            throw new BizException("该账号为平台保留账号，请更换");
        }
        String password = f.password() == null ? "" : f.password();
        if (password.length() < 8 || password.length() > 32) {
            throw new BizException("密码长度需为 8-32 位");
        }
        String orgCode = trim(f.orgCode());
        if (orgCode != null && (orgCode.length() < 6 || orgCode.length() > 64)) {
            throw new BizException("统一社会信用代码格式不正确");
        }
        if (count("SELECT COUNT(*) FROM sys_user WHERE username = ?", username) > 0) {
            throw new BizException("该登录账号已被占用，请更换");
        }
        if (count("SELECT COUNT(*) FROM sys_register_apply WHERE username = ? AND status IN (?,?)",
                username, PENDING_PROVINCE, PENDING_NATIONAL) > 0) {
            throw new BizException("该登录账号已有待审批的注册申请");
        }
        if (orgCode != null && count("SELECT COUNT(*) FROM sys_register_apply WHERE org_code = ? AND status IN (?,?)",
                orgCode, PENDING_PROVINCE, PENDING_NATIONAL) > 0) {
            throw new BizException("该机构已有待审批的注册申请");
        }
        Long licenseFileId = f.licenseFileId();
        if (licenseFileId != null && count("SELECT COUNT(*) FROM sys_file WHERE id = ? AND biz_type = 'REG_LICENSE' AND deleted = 0",
                licenseFileId) == 0) {
            throw new BizException("资质附件不存在，请重新上传");
        }

        String realName = trim(f.realName());
        if (realName == null) {
            realName = contactName;
        }
        String province = defaultIfBlank(f.province(), "贵州省");
        String tempNo = "TMP-" + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sys_register_apply (apply_no, org_type, org_name, short_name, org_code, legal_person,
                    contact_name, contact_phone, email, province, city, district, address, industry_type,
                    industry_code, license_file_id, username, password_hash, real_name, status)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                tempNo, orgType, orgName, trim(f.shortName()), orgCode, trim(f.legalPerson()),
                contactName, phone, trim(f.email()), province, trim(f.city()), trim(f.district()),
                trim(f.address()), trim(f.industryType()), trim(f.industryCode()), licenseFileId,
                username, passwordEncoder.encode(password), realName, PENDING_PROVINCE);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (id == null || id <= 0) {
            throw new BizException("注册申请保存失败，请稍后重试");
        }
        String applyNo = "REG-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + String.format("%06d", id);
        jdbc.update("UPDATE sys_register_apply SET apply_no = ? WHERE id = ?", applyNo, id);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applyNo", applyNo);
        payload.put("orgType", orgType);
        payload.put("orgName", orgName);
        payload.put("orgCode", orgCode);
        payload.put("username", username);
        payload.put("stage", "SUBMITTED");
        payload.put("status", PENDING_PROVINCE);
        var block = hashChain.append("REGISTER", id, applyNo, payload, null);
        jdbc.update("UPDATE sys_register_apply SET hash_chain_seq = ? WHERE id = ?", block.getBlockSeq(), id);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("applyNo", applyNo);
        out.put("status", PENDING_PROVINCE);
        out.put("statusText", statusText(PENDING_PROVINCE));
        out.put("username", username);
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        return out;
    }

    /** 公开进度查询：受理编号 + 预留手机号双重校验，避免遍历他人申请 */
    public Map<String, Object> query(String applyNo, String phone) {
        String no = required(applyNo, "受理编号不能为空");
        String p = required(phone, "联系电话不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + COLUMNS + " FROM sys_register_apply WHERE apply_no = ? AND contact_phone = ? LIMIT 1",
                no, p);
        if (rows.isEmpty()) {
            throw new BizException(404, "未找到匹配的注册申请，请核对受理编号与联系电话");
        }
        Map<String, Object> row = rows.get(0);
        row.put("statusText", statusText(String.valueOf(row.get("status"))));
        row.remove("licenseFileId");
        return row;
    }

    /** 审批列表：status 为空时返回全部（最多 200 条）；REGION 账号仅限本市申请 */
    public List<Map<String, Object>> list(String status) {
        String s = trim(status);
        String city = DataScopeContext.regionCity();
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT ").append(COLUMNS).append(" FROM sys_register_apply WHERE 1=1");
        if (s != null) {
            sql.append(" AND status = ?");
            args.add(s);
        }
        if (city != null) {
            sql.append(" AND city = ?");
            args.add(city);
        }
        sql.append(" ORDER BY create_time DESC LIMIT 200");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());
        rows.forEach(r -> r.put("statusText", statusText(String.valueOf(r.get("status")))));
        return rows;
    }

    private void requireSameCity(Map<String, Object> row) {
        String city = DataScopeContext.regionCity();
        if (city == null) {
            return;
        }
        Object applyCity = row.get("city");
        if (applyCity == null || !city.equals(String.valueOf(applyCity))) {
            throw new BizException(403, "无权处理其他市州的注册申请");
        }
    }

    /** 省级初审通过：转入国家终审队列 */
    public Map<String, Object> provinceApprove(long id, String opinion, LoginUser operator) {
        Map<String, Object> row = load(id);
        requireSameCity(row);
        requireStatus(row, PENDING_PROVINCE, "该申请不在待省级审批状态");
        String op = defaultIfBlank(opinion, "材料齐全，同意报国家终审");
        jdbc.update("""
                UPDATE sys_register_apply
                   SET status = ?, province_opinion = ?, province_by = ?, province_by_name = ?, province_time = NOW()
                 WHERE id = ? AND status = ?
                """, PENDING_NATIONAL, op, operatorId(operator), operatorName(operator), id, PENDING_PROVINCE);
        appendChain(id, "PROVINCE_APPROVED", row, PENDING_NATIONAL, op, operator);
        return load(id);
    }

    /** 省级驳回：流程终止，可修改后重新申请 */
    public Map<String, Object> rejectByProvince(long id, String opinion, LoginUser operator) {
        Map<String, Object> row = load(id);
        requireSameCity(row);
        requireStatus(row, PENDING_PROVINCE, "该申请不在待省级审批状态");
        String op = required(opinion, "驳回原因不能为空");
        jdbc.update("""
                UPDATE sys_register_apply
                   SET status = ?, province_opinion = ?, province_by = ?, province_by_name = ?, province_time = NOW()
                 WHERE id = ? AND status = ?
                """, REJECTED, op, operatorId(operator), operatorName(operator), id, PENDING_PROVINCE);
        appendChain(id, "PROVINCE_REJECTED", row, REJECTED, op, operator);
        return load(id);
    }

    /** 国家终审驳回：退回省级备案，流程终止 */
    public Map<String, Object> rejectByNational(long id, String opinion, LoginUser operator) {
        Map<String, Object> row = load(id);
        requireStatus(row, PENDING_NATIONAL, "该申请不在待国家终审状态");
        String op = required(opinion, "驳回原因不能为空");
        jdbc.update("""
                UPDATE sys_register_apply
                   SET status = ?, national_opinion = ?, national_by = ?, national_by_name = ?, national_time = NOW()
                 WHERE id = ? AND status = ?
                """, REJECTED, op, operatorId(operator), operatorName(operator), id, PENDING_NATIONAL);
        appendChain(id, "NATIONAL_REJECTED", row, REJECTED, op, operator);
        return load(id);
    }

    /**
     * 国家终审通过：在同一事务内创建机构、登录账号、角色绑定，并回写申请单。
     * 账号密码为申请人提交时设置的 BCrypt 哈希，审批人不可见明文。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> nationalApprove(long id, String opinion, LoginUser operator) {
        Map<String, Object> row = load(id);
        requireStatus(row, PENDING_NATIONAL, "该申请不在待国家终审状态");
        String username = String.valueOf(row.get("username"));
        String orgType = String.valueOf(row.get("orgType"));
        Long applicantUser = jdbc.queryForList("SELECT id FROM sys_user WHERE username = ? LIMIT 1", Long.class, username)
                .stream().findFirst().orElse(null);
        if (applicantUser != null) {
            throw new BizException("登录账号 " + username + " 已被占用，无法开通，请驳回后让申请人更换账号");
        }

        String userType = ORG_AGENCY.equals(orgType) ? "AGENCY" : "ENTERPRISE";
        Long operatorId = operatorId(operator);
        jdbc.update("""
                INSERT INTO sys_org (org_type, name, short_name, org_code, parent_id, province, city, district,
                    address, industry_code, industry_type, legal_person, contact_name, contact_phone,
                    status, create_by)
                VALUES (?,?,?,?,0,?,?,?,?,?,?,?,?,?, 'ENABLED', ?)
                """,
                userType, row.get("orgName"), row.get("shortName"), row.get("orgCode"),
                defaultIfBlank((String) row.get("province"), "贵州省"), row.get("city"), row.get("district"),
                row.get("address"), row.get("industryCode"), row.get("industryType"),
                row.get("legalPerson"), row.get("contactName"), row.get("contactPhone"), operatorId);
        Long orgId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (orgId == null || orgId <= 0) {
            throw new BizException("机构创建失败");
        }

        String passwordHash = jdbc.queryForObject(
                "SELECT password_hash FROM sys_register_apply WHERE id = ?", String.class, id);
        try {
            jdbc.update("""
                    INSERT INTO sys_user (org_id, username, password, real_name, phone, email, user_type,
                        position, status, create_by)
                    VALUES (?,?,?,?,?,?,?,?, 'ENABLED', ?)
                    """,
                    orgId, username, passwordHash, row.get("realName"), row.get("contactPhone"),
                    row.get("email"), userType, "注册账号", operatorId);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new BizException("登录账号已被占用，无法开通，请驳回后让申请人更换账号");
        }
        Long userId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        String roleCode = ORG_AGENCY.equals(orgType) ? "AGENCY_REVIEWER" : "ENT_ADMIN";
        List<Long> roleIds = jdbc.queryForList(
                "SELECT id FROM sys_role WHERE role_code = ? AND deleted = 0 LIMIT 1", Long.class, roleCode);
        if (!roleIds.isEmpty() && roleIds.get(0) != null) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?,?)", userId, roleIds.get(0));
        } else {
            log.warn("注册开通账号 {} 未找到角色 {}，仅按 user_type 授权", username, roleCode);
        }

        String op = defaultIfBlank(opinion, "终审通过，同意开通账号");
        jdbc.update("""
                UPDATE sys_register_apply
                   SET status = ?, national_opinion = ?, national_by = ?, national_by_name = ?,
                       national_time = NOW(), org_id = ?, user_id = ?
                 WHERE id = ? AND status = ?
                """, APPROVED, op, operatorId, operatorName(operator), orgId, userId, id, PENDING_NATIONAL);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applyNo", row.get("applyNo"));
        payload.put("orgId", orgId);
        payload.put("userId", userId);
        payload.put("username", username);
        payload.put("orgType", orgType);
        payload.put("stage", "NATIONAL_APPROVED");
        payload.put("status", APPROVED);
        var block = hashChain.append("REGISTER", id, String.valueOf(row.get("applyNo")), payload, operatorId);
        jdbc.update("UPDATE sys_register_apply SET hash_chain_seq = ? WHERE id = ?", block.getBlockSeq(), id);

        Map<String, Object> out = load(id);
        out.put("orgId", orgId);
        out.put("userId", userId);
        out.put("username", username);
        out.put("blockSeq", block.getBlockSeq());
        out.put("chainHash", block.getDataHash());
        out.put("loginTip", "账号已开通，请使用申请时设置的密码登录");
        return out;
    }

    private Map<String, Object> load(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT " + COLUMNS + " FROM sys_register_apply WHERE id = ? LIMIT 1", id);
        if (rows.isEmpty()) {
            throw new BizException(404, "注册申请不存在");
        }
        Map<String, Object> row = rows.get(0);
        row.put("statusText", statusText(String.valueOf(row.get("status"))));
        return row;
    }

    private void appendChain(long id, String stage, Map<String, Object> row, String status,
                             String opinion, LoginUser operator) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applyNo", row.get("applyNo"));
        payload.put("orgName", row.get("orgName"));
        payload.put("orgType", row.get("orgType"));
        payload.put("username", row.get("username"));
        payload.put("stage", stage);
        payload.put("status", status);
        payload.put("opinion", opinion);
        var block = hashChain.append("REGISTER", id, String.valueOf(row.get("applyNo")), payload,
                operatorId(operator));
        jdbc.update("UPDATE sys_register_apply SET hash_chain_seq = ? WHERE id = ?", block.getBlockSeq(), id);
    }

    private void requireStatus(Map<String, Object> row, String expect, String message) {
        if (!expect.equals(String.valueOf(row.get("status")))) {
            throw new BizException(message + "（当前：" + statusText(String.valueOf(row.get("status"))) + "）");
        }
    }

    private int count(String sql, Object... args) {
        Integer n = jdbc.queryForObject(sql, Integer.class, args);
        return n == null ? 0 : n;
    }

    private long operatorId(LoginUser lu) {
        return lu != null && lu.getId() != null ? lu.getId() : 0L;
    }

    private String operatorName(LoginUser lu) {
        if (lu == null) {
            return "系统";
        }
        return lu.getRealName() == null || lu.getRealName().isBlank() ? lu.getUsername() : lu.getRealName();
    }

    private static String upper(String s) {
        String t = trim(s);
        return t == null ? "" : t.toUpperCase(Locale.ROOT);
    }

    private static String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String required(String s, String message) {
        String t = trim(s);
        if (t == null) {
            throw new BizException(message);
        }
        return t;
    }

    private static String defaultIfBlank(String s, String def) {
        String t = trim(s);
        return t == null ? def : t;
    }

    public static String statusText(String status) {
        return switch (status == null ? "" : status) {
            case PENDING_PROVINCE -> "待省级初审";
            case PENDING_NATIONAL -> "待国家终审";
            case APPROVED -> "已通过";
            case REJECTED -> "已驳回";
            default -> status == null ? "" : status;
        };
    }
}
