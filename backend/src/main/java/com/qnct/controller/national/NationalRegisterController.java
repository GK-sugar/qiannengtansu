package com.qnct.controller.national;

import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import com.qnct.service.RegisterService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 国家级审批端 · 注册终审：省级已通过的企业 / 核查机构申请在此终审，
 * 通过后自动创建 sys_org、sys_user 并绑定角色，全程写入哈希链。
 */
@RestController
@RequestMapping("/api/v1/national/register")
public class NationalRegisterController {

    private final RegisterService registerService;

    public NationalRegisterController(RegisterService registerService) {
        this.registerService = registerService;
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) String status) {
        return Result.ok(registerService.list(status));
    }

    @PostMapping("/{id}/approve")
    public Result<Map<String, Object>> approve(@PathVariable long id, @RequestBody(required = false) Map<String, String> body) {
        LoginUser lu = SecurityUtils.current();
        return Result.ok(registerService.nationalApprove(id, opinion(body), lu));
    }

    @PostMapping("/{id}/reject")
    public Result<Map<String, Object>> reject(@PathVariable long id, @RequestBody(required = false) Map<String, String> body) {
        LoginUser lu = SecurityUtils.current();
        return Result.ok(registerService.rejectByNational(id, opinion(body), lu));
    }

    private String opinion(Map<String, String> body) {
        return body == null ? null : body.get("opinion");
    }
}
