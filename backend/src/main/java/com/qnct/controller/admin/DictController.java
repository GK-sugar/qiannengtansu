package com.qnct.controller.admin;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.SysConfig;
import com.qnct.entity.SysDictItem;
import com.qnct.entity.SysDictType;
import com.qnct.mapper.SysConfigMapper;
import com.qnct.mapper.SysDictItemMapper;
import com.qnct.mapper.SysDictTypeMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 超管端 · 系统数据字典与基础配置：行业分类/物料分类/省份区域/排放源 + sys_config
 * 查询/写入失败直接抛出，由全局异常处理统一返回错误；不再静默返回空列表或假成功。
 */
@RestController
@RequestMapping("/api/v1/admin/dict")
public class DictController {

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;
    private final SysConfigMapper configMapper;

    public DictController(SysDictTypeMapper typeMapper, SysDictItemMapper itemMapper, SysConfigMapper configMapper) {
        this.typeMapper = typeMapper;
        this.itemMapper = itemMapper;
        this.configMapper = configMapper;
    }

    @GetMapping("/types")
    public Result<List<SysDictType>> types() {
        return Result.ok(typeMapper.selectList(new LambdaQueryWrapper<SysDictType>().orderByAsc(SysDictType::getId)));
    }

    @PostMapping("/types")
    public Result<Map<String, Object>> saveType(@RequestBody SysDictType type) {
        type.setStatus(type.getStatus() == null ? "ENABLED" : type.getStatus());
        type.setCreateTime(LocalDateTime.now());
        type.setUpdateTime(LocalDateTime.now());
        try {
            typeMapper.insert(type);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "字典类型编码已存在：" + type.getDictCode());
        }
        return Result.ok(Map.of("saved", true));
    }

    @GetMapping("/types/{code}/items")
    public Result<List<SysDictItem>> items(@PathVariable String code) {
        return Result.ok(itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getDictCode, code).orderByAsc(SysDictItem::getSort)));
    }

    /** 全量字典项（前端按 dictCode 分组，避免逐类请求） */
    @GetMapping({"/items", "/allItems"})
    public Result<List<SysDictItem>> allItems() {
        return Result.ok(itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .orderByAsc(SysDictItem::getDictCode).orderByAsc(SysDictItem::getSort)));
    }

    @PostMapping("/types/{code}/items")
    public Result<Map<String, Object>> saveItem(@PathVariable String code, @RequestBody SysDictItem item) {
        item.setDictCode(code);
        item.setCreateTime(LocalDateTime.now());
        try {
            itemMapper.insert(item);
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "字典项编码已存在：" + code + " / " + item.getItemValue());
        }
        return Result.ok(Map.of("saved", true));
    }

    @PutMapping("/items/{id}")
    public Result<Map<String, Object>> updateItem(@PathVariable Long id, @RequestBody SysDictItem item) {
        item.setId(id);
        int n = itemMapper.updateById(item);
        if (n == 0) {
            throw new BizException(404, "字典项不存在或已删除");
        }
        return Result.ok(Map.of("saved", true));
    }

    @DeleteMapping("/items/{id}")
    public Result<Map<String, Object>> deleteItem(@PathVariable Long id) {
        int n = itemMapper.deleteById(id);
        if (n == 0) {
            throw new BizException(404, "字典项不存在或已删除");
        }
        return Result.ok(Map.of("deleted", true));
    }

    @GetMapping("/config")
    public Result<List<SysConfig>> config() {
        return Result.ok(configMapper.selectList(new LambdaQueryWrapper<SysConfig>().orderByAsc(SysConfig::getId)));
    }

    @PutMapping("/config")
    public Result<Map<String, Object>> saveConfig(@RequestBody SysConfig cfg) {
        cfg.setUpdateTime(LocalDateTime.now());
        if (cfg.getId() == null) {
            configMapper.insert(cfg);
        } else {
            int n = configMapper.updateById(cfg);
            if (n == 0) {
                throw new BizException(404, "配置项不存在或已删除");
            }
        }
        return Result.ok(Map.of("saved", true));
    }
}
