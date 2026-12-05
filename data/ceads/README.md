# CEADs 公开数据（国家级宏观预测页数据源）

本目录数据来自中国碳核算数据库 CEADs，用于 `nat_emission_year`、`prov_emission_year`、`nat_sector_emission` 三张表。

- 下载地址：https://www.ceads.net/data/province/
- 原始单位：Mt（百万吨 CO₂），系统内按 1 亿吨 = 100 Mt 换算
- 文件：
  - `China_National_Apparent_CO2_Emission_Inventory_(1997-2022).xlsx`：全国表观排放
  - `China_National_Sectoral_CO2_Emission_Inventory_(1997-2022).xlsx`：全国分部门排放（Scope 1）
  - `China_Provincial_Apparent_CO2_Emission_Inventory_(1997-2022).xlsx`：省级表观排放
- 引用：Shan et al. (2018, 2020), Guan et al. (2021), Xu et al. (2024)，详见各文件 NOTE 页
- 导入：`python scripts/import_ceads.py` 生成 `data/ceads/generated/seed_ceads_emission_data.sql`；当前数据已由 Flyway `V5__ceads_emission_data.sql` 写入。后续如需更新，基于生成结果新增一个 Flyway 迁移，不要直接改已执行的 V5

口径说明：省级表观清单存在跨省煤炭调运与电力热力重复核算，省份合计高于全国总量，省域排名仅反映该清单口径；预测曲线为模型外推，不代表官方统计。
