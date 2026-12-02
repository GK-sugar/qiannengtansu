package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("sc_scope3_rule")
public class Scope3Rule {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 物料/服务类别 */
    private String category;
    /** 分摊方法：PHYSICAL/ECONOMIC/USER_ACTIVITY/AVERAGE */
    private String method;
    private String description;
    private String formula;
    /** 默认排放因子 kgCO2e/单位 */
    private BigDecimal factorValue;
    private String unit;
    /** Scope 3 子类别 1-15 */
    private Integer scope;
    private Integer enabled;
    private String source;
}
