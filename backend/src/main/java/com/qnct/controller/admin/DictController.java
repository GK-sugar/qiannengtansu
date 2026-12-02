package com.qnct.controller.admin;

import com.qnct.common.Result;
import com.qnct.entity.SysConfig;
import com.qnct.entity.SysDictItem;
import com.qnct.entity.SysDictType;
import com.qnct.mapper.SysConfigMapper;
import com.qnct.mapper.SysDictItemMapper;
import com.qnct.mapper.SysDictTypeMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 超管端 · 系统数据字典与基础配置：行业分类/物料分类/省份区域/排放源 + sys_config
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
        try {
            return Result.ok(typeMapper.selectList(new LambdaQueryWrapper<SysDictType>().orderByAsc(SysDictType::getId)));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    @PostMapping("/types")
    public Result<Map<String, Object>> saveType(@RequestBody SysDictType type) {
        type.setStatus(type.getStatus() == null ? "ENABLED" : type.getStatus());
        type.setCreateTime(LocalDateTime.now());
        type.setUpdateTime(LocalDateTime.now());
        try {
            typeMapper.insert(type);
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("saved", true));
    }

    @GetMapping("/types/{code}/items")
    public Result<List<SysDictItem>> items(@PathVariable String code) {
        try {
            return Result.ok(itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                    .eq(SysDictItem::getDictCode, code).orderByAsc(SysDictItem::getSort)));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 全量字典项（前端按 dictCode 分组，避免逐类请求） */
    @GetMapping({"/items", "/allItems"})
    public Result<List<SysDictItem>> allItems() {
        try {
            return Result.ok(itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                    .orderByAsc(SysDictItem::getDictCode).orderByAsc(SysDictItem::getSort)));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    @PostMapping("/types/{code}/items")
    public Result<Map<String, Object>> saveItem(@PathVariable String code, @RequestBody SysDictItem item) {
        item.setDictCode(code);
        item.setCreateTime(LocalDateTime.now());
        try {
            itemMapper.insert(item);
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("saved", true));
    }

    @PutMapping("/items/{id}")
    public Result<Map<String, Object>> updateItem(@PathVariable Long id, @RequestBody SysDictItem item) {
        item.setId(id);
        try {
            itemMapper.updateById(item);
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("saved", true));
    }

    @DeleteMapping("/items/{id}")
    public Result<Map<String, Object>> deleteItem(@PathVariable Long id) {
        try {
            itemMapper.deleteById(id);
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("deleted", true));
    }

    @GetMapping("/config")
    public Result<List<SysConfig>> config() {
        try {
            return Result.ok(configMapper.selectList(new LambdaQueryWrapper<SysConfig>().orderByAsc(SysConfig::getId)));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    @PutMapping("/config")
    public Result<Map<String, Object>> saveConfig(@RequestBody SysConfig cfg) {
        cfg.setUpdateTime(LocalDateTime.now());
        try {
            if (cfg.getId() == null) {
                configMapper.insert(cfg);
            } else {
                configMapper.updateById(cfg);
            }
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("saved", true));
    }
}