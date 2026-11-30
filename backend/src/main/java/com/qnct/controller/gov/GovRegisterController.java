package com.qnct.controller.gov;

import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import com.qnct.service.RegisterService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 省厅端 · 注册初审：企业 / 核查机构申请先由省级核验资质，再报国家终审。
 */
@RestController
@RequestMapping("/api/v1/gov/register")
public class GovRegisterController {

    private final RegisterService registerService;

    public GovRegisterController(RegisterService registerService) {
        this.registerService = registerService;
    }

    /** status 为空返回全部；PENDING_PROVINCE / PENDING_NATIONAL / APPROVED / REJECTED 可筛选 */
    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) String status) {
        return Result.ok(registerService.list(status));
    }

    @PostMapping("/{id}/approve")
    public Result<Map<String, Object>> approve(@PathVariable long id, @RequestBody(required = false) Map<String, String> body) {
        LoginUser lu = SecurityUtils.current();
        return Result.ok(registerService.provinceApprove(id, opinion(body), lu));
    }

    @PostMapping("/{id}/reject")
    public Result<Map<String, Object>> reject(@PathVariable long id, @RequestBody(required = false) Map<String, String> body) {
        LoginUser lu = SecurityUtils.current();
        return Result.ok(registerService.rejectByProvince(id, opinion(body), lu));
    }

    private String opinion(Map<String, String> body) {
        return body == null ? null : body.get("opinion");
    }
}
