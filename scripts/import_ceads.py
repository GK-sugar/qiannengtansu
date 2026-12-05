import json
import os
import sys
import pandas as pd

DL = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.expanduser('~'), 'Downloads')
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, 'data', 'ceads')
GENERATED_DIR = os.path.join(OUT_DIR, 'generated')
os.makedirs(OUT_DIR, exist_ok=True)
os.makedirs(GENERATED_DIR, exist_ok=True)

NATIONAL = os.path.join(DL, 'China_National_Apparent_CO2_Emission_Inventory_(1997-2022).xlsx')
PROVINCIAL = os.path.join(DL, 'China_Provincial_Apparent_CO2_Emission_Inventory_(1997-2022).xlsx')
SECTORAL = os.path.join(DL, 'China_National_Sectoral_CO2_Emission_Inventory_(1997-2022).xlsx')

PROVINCE_CN = {
    'Beijing': '北京市', 'Tianjin': '天津市', 'Hebei': '河北省', 'Shanxi': '山西省',
    'Inner mongolia': '内蒙古自治区', 'Liaoning': '辽宁省', 'Jilin': '吉林省',
    'Heilongjiang': '黑龙江省', 'Shanghai': '上海市', 'Jiangsu': '江苏省',
    'Zhejiang': '浙江省', 'Anhui': '安徽省', 'Fujian': '福建省', 'Jiangxi': '江西省',
    'Shandong': '山东省', 'Henan': '河南省', 'Hubei': '湖北省', 'Hunan': '湖南省',
    'Guangdong': '广东省', 'Guangxi': '广西壮族自治区', 'Hainan': '海南省',
    'Chongqing': '重庆市', 'Sichuan': '四川省', 'Guizhou': '贵州省', 'Yunnan': '云南省',
    'Shaanxi': '陕西省', 'Gansu': '甘肃省', 'Qinghai': '青海省',
    'Ningxia': '宁夏回族自治区', 'Xinjiang': '新疆维吾尔自治区',
}


def esc(v):
    return str(v).replace('\\', '\\\\').replace("'", "''")


def num(v):
    try:
        f = float(v)
    except (TypeError, ValueError):
        return None
    if pd.isna(f):
        return None
    return round(f, 3)


lines = [
    "SET NAMES utf8mb4;",
    "CREATE TABLE IF NOT EXISTS nat_emission_year ("
    " year INT NOT NULL PRIMARY KEY,"
    " emission_mt DECIMAL(18,3) NOT NULL,"
    " source VARCHAR(64) NOT NULL DEFAULT 'CEADs apparent inventory (1997-2022)',"
    " update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP"
    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
    "CREATE TABLE IF NOT EXISTS prov_emission_year ("
    " province VARCHAR(32) NOT NULL,"
    " year INT NOT NULL,"
    " emission_mt DECIMAL(18,3) NOT NULL,"
    " PRIMARY KEY (province, year)"
    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
    "CREATE TABLE IF NOT EXISTS nat_sector_emission ("
    " year INT NOT NULL,"
    " sector VARCHAR(160) NOT NULL,"
    " emission_mt DECIMAL(18,3) NOT NULL,"
    " PRIMARY KEY (year, sector)"
    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;",
    "DELETE FROM nat_emission_year;",
    "DELETE FROM prov_emission_year;",
    "DELETE FROM nat_sector_emission;",
]

# 1) 全国表观
df = pd.read_excel(NATIONAL, sheet_name='emissions', header=None)
year_cols = {}
for j in range(2, df.shape[1]):
    try:
        year_cols[j] = int(float(df.iloc[0, j]))
    except (TypeError, ValueError):
        pass
total_row = None
for i in range(df.shape[0]):
    if str(df.iloc[i, 0]).startswith('Total apparent'):
        total_row = i
        break
if total_row is None:
    raise SystemExit('national total row not found')
national = []
for j, year in year_cols.items():
    v = num(df.iloc[total_row, j])
    if v is not None:
        national.append((year, v))
if len(national) != 26:
    raise SystemExit(f'expected 26 national years, got {len(national)}')
for year, v in national:
    lines.append(f"INSERT INTO nat_emission_year(year, emission_mt) VALUES({year},{v});")

# 2) 省级表观
xl = pd.ExcelFile(PROVINCIAL)
prov_rows = []
for sh in xl.sheet_names:
    if not sh.isdigit():
        continue
    year = int(sh)
    d = pd.read_excel(PROVINCIAL, sheet_name=sh, header=None)
    header = [str(x).strip() for x in d.iloc[0].tolist()]
    row_idx = None
    for i in range(d.shape[0]):
        label0 = str(d.iloc[i, 0])
        label1 = str(d.iloc[i, 1])
        if label0.startswith('Total apparent') or label1.startswith('Total apparent'):
            row_idx = i
            break
    if row_idx is None:
        raise SystemExit(f'province total row missing in {year}')
    for j in range(2, d.shape[1]):
        name = header[j] if j < len(header) else ''
        if name not in PROVINCE_CN:
            continue
        v = num(d.iloc[row_idx, j])
        if v is not None:
            prov_rows.append((year, PROVINCE_CN[name], v))
if not prov_rows:
    raise SystemExit('no province rows parsed')
for year, name, v in prov_rows:
    lines.append(f"INSERT INTO prov_emission_year(province, year, emission_mt) VALUES('{esc(name)}',{year},{v});")

# 3) 全国分部门（Scope 1）
d = pd.read_excel(SECTORAL, sheet_name='Sum-Sec-Scope 1', header=None)
year_cols = {}
for i in range(min(5, d.shape[0])):
    candidate = {}
    for j in range(1, d.shape[1]):
        try:
            y = float(d.iloc[i, j])
        except (TypeError, ValueError):
            continue
        if 1990 <= y <= 2100:
            candidate[j] = int(y)
    if len(candidate) >= 20:
        year_cols = candidate
        header_row = i
        break
if not year_cols:
    raise SystemExit('sector year header not found')
sector_rows = []
for i in range(d.shape[0]):
    name = d.iloc[i, 0]
    if pd.isna(name) or str(name).strip() in ('', 'TotalEmissions', 'Emission_Inventory'):
        continue
    for j, year in year_cols.items():
        v = num(d.iloc[i, j])
        if v is not None:
            sector_rows.append((year, str(name).strip(), v))
if not sector_rows:
    raise SystemExit('no sector rows parsed')
for year, name, v in sector_rows:
    lines.append(f"INSERT INTO nat_sector_emission(year, sector, emission_mt) VALUES({year},'{esc(name)}',{v});")

sql_path = os.path.join(GENERATED_DIR, 'seed_ceads_emission_data.sql')
with open(sql_path, 'w', encoding='utf-8', newline='\n') as f:
    f.write('\n'.join(lines) + '\n')

print(json.dumps({
    'national_rows': len(national),
    'province_rows': len(prov_rows),
    'sector_years_rows': len(sector_rows),
    'sql': sql_path,
    'national_last': national[-3:],
    'province_2022_sample': [r for r in prov_rows if r[0] == 2022][:3],
}, ensure_ascii=True))
