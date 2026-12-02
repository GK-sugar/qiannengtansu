package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.Result;
import com.qnct.entity.EntLogisticsTrip;
import com.qnct.mapper.EntLogisticsTripMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.service.GeoService;
import com.qnct.util.IdGen;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 物流追踪。
 *
 * 真实路线原则：
 * 1. 国内公路运输统一调用高德驾车路径规划，轨迹来自真实道路 steps[].polyline；
 * 2. 后端保存运单时重新规划一次，不信任前端传入的轨迹，杜绝直线/贝塞尔/手工航点入库；
 * 3. 高德驾车只覆盖中国境内道路，水运/铁路/跨境海运明确拒绝，不伪造航线；
 * 4. 没有任何演示运单回退，没数据就返回空列表。
 */
@RestController
@RequestMapping("/api/v1/enterprise/logistics")
public class LogisticsController {

    /** F4 范围三货运排放因子默认值：kgCO2e/(t·km)，来自 IPCC 2006 / 中国交通运输部指南。 */
    private static final double F4_FACTOR_ROAD   = 0.062;
    private static final double F4_FACTOR_RAIL   = 0.036;
    private static final double F4_FACTOR_WATER  = 0.012;
    private static final double F4_FACTOR_AIR    = 0.560;
    private static final double F4_FACTOR_PIPE   = 0.002;

    private final GeoService geo;
    private final EntLogisticsTripMapper tripMapper;
    private final ObjectMapper objectMapper;

    public LogisticsController(GeoService geo, EntLogisticsTripMapper tripMapper, ObjectMapper objectMapper) {
        this.geo = geo;
        this.tripMapper = tripMapper;
        this.objectMapper = objectMapper;
    }

    /** 真实运单列表；无数据返回空列表，不再回退演示运单。 */
    @GetMapping("/trips")
    public Result<List<Map<String, Object>>> trips() {
        try {
            List<EntLogisticsTrip> rows = tripMapper.selectList(new LambdaQueryWrapper<EntLogisticsTrip>()
                    .eq(EntLogisticsTrip::getOrgId, SecurityUtils.orgId())
                    .orderByDesc(EntLogisticsTrip::getCreateTime)
                    .last("limit 30"));
            List<Map<String, Object>> out = new ArrayList<>();
            for (EntLogisticsTrip t : rows) {
                out.add(tripView(t));
            }
            return Result.ok(out);
        } catch (Exception e) {
            return Result.fail(500, "运输记录读取失败，请稍后重试");
        }
    }

    /**
     * 真实道路规划（只规划、不落库）。
     * 请求：{ fromLng, fromLat, toLng, toLat, transportMode?, strategy? }
     * 返回：{ points:[[lng,lat],...], distanceKm, durationSec, durationMin, steps, source }
     */
    @PostMapping("/route")
    public Result<Map<String, Object>> planRoute(@RequestBody Map<String, Object> body) {
        double fromLng = dbl(body.get("fromLng"));
        double fromLat = dbl(body.get("fromLat"));
        double toLng = dbl(body.get("toLng"));
        double toLat = dbl(body.get("toLat"));
        if (!GeoService.validLngLat(fromLng, fromLat) || !GeoService.validLngLat(toLng, toLat)) {
            return Result.fail(400, "请提供有效的起终点经纬度");
        }
        String mode = str(body.get("transportMode"), "公路");
        if (!mode.contains("公路")) {
            return Result.fail(400, "真实路径规划目前仅支持公路运输；水运/铁路需接入对应的真实航线或班列数据源");
        }
        if (!GeoService.withinChinaRoadNetwork(fromLng, fromLat)
                || !GeoService.withinChinaRoadNetwork(toLng, toLat)) {
            return Result.fail(400, "高德驾车路径规划仅支持中国境内道路；跨境海运请接入真实航运/AIS 航线服务，不能用手工航点冒充");
        }
        Map<String, Object> route = geo.drivingRoute(fromLng, fromLat, toLng, toLat, (int) dbl(body.get("strategy")));
        if (route == null) {
            return Result.fail(503, "真实路径规划不可用：请检查高德 Web 服务 Key、配额，或起终点是否在中国境内");
        }
        return Result.ok(route);
    }

    /**
     * 保存真实公路运单。
     * 客户端只提交起终点、车牌、载重与路线偏好；后端重新调用高德规划并入库真实轨迹。
     * 不接受客户端直接提交 route 点串，避免把直线/演示轨迹写进数据库。
     */
    @PostMapping("/trips")
    public Result<Map<String, Object>> addTrip(@RequestBody Map<String, Object> body) {
        double fromLng = dbl(body.get("fromLng"));
        double fromLat = dbl(body.get("fromLat"));
        double toLng = dbl(body.get("toLng"));
        double toLat = dbl(body.get("toLat"));
        if (!GeoService.validLngLat(fromLng, fromLat) || !GeoService.validLngLat(toLng, toLat)) {
            return Result.fail(400, "请提供有效的起终点经纬度，不能保存无真实轨迹的运单");
        }
        String mode = str(body.get("transportMode"), "公路");
        if (!mode.contains("公路")) {
            return Result.fail(400, "当前仅支持保存真实公路运输；水运/铁路请接入真实航线数据源后再保存");
        }
        if (!GeoService.withinChinaRoadNetwork(fromLng, fromLat)
                || !GeoService.withinChinaRoadNetwork(toLng, toLat)) {
            return Result.fail(400, "高德驾车路径规划仅支持中国境内道路，跨境运输不能按驾车路线入库");
        }
        String plateNo = str(body.get("plateNo"), "");
        String startName = str(body.get("startName"), "");
        String endName = str(body.get("endName"), "");
        if (plateNo.isBlank() || startName.isBlank() || endName.isBlank()) {
            return Result.fail(400, "请填写车牌号、起点和终点");
        }
        double weightT = dbl(body.get("weightT"));
        if (weightT <= 0 || weightT > 200) {
            return Result.fail(400, "请填写有效的货物载重（0-200 吨）");
        }

        Map<String, Object> route = geo.drivingRoute(fromLng, fromLat, toLng, toLat, (int) dbl(body.get("strategy")));
        if (route == null) {
            return Result.fail(503, "真实路径规划不可用，运输记录未保存");
        }
        List<double[]> points = routePoints(route.get("points"));
        double km = dbl(route.get("distanceKm"));
        if (points.size() < 2 || km <= 0) {
            return Result.fail(503, "高德未返回有效道路轨迹，运输记录未保存");
        }

        double emissionT = weightT * km * F4_FACTOR_ROAD / 1000.0;
        EntLogisticsTrip t = new EntLogisticsTrip();
        t.setTripNo(IdGen.bizNo("TR"));
        t.setOrgId(SecurityUtils.orgId());
        t.setScFlowId(lng(body.get("scFlowId"), null));
        t.setPlateNo(plateNo);
        t.setTransportMode(mode);
        t.setStartName(startName);
        t.setEndName(endName);
        t.setStatus("IN_TRANSIT");
        t.setStartTime(LocalDateTime.now());
        t.setCreateTime(LocalDateTime.now());
        t.setUpdateTime(LocalDateTime.now());
        t.setStartLng(BigDecimal.valueOf(points.get(0)[0]));
        t.setStartLat(BigDecimal.valueOf(points.get(0)[1]));
        t.setEndLng(BigDecimal.valueOf(points.get(points.size() - 1)[0]));
        t.setEndLat(BigDecimal.valueOf(points.get(points.size() - 1)[1]));
        t.setMileageKm(BigDecimal.valueOf(km).setScale(3, RoundingMode.HALF_UP));

        Map<String, Object> routeJson = new LinkedHashMap<>();
        routeJson.put("points", points);
        routeJson.put("source", route.get("source"));
        routeJson.put("distanceKm", km);
        routeJson.put("durationSec", route.get("durationSec"));
        routeJson.put("durationMin", route.get("durationMin"));
        routeJson.put("steps", route.get("steps"));
        routeJson.put("strategy", route.get("strategy"));
        routeJson.put("weightT", weightT);
        routeJson.put("emissionT", round4(emissionT));
        try {
            t.setRouteJson(objectMapper.writeValueAsString(routeJson));
        } catch (Exception e) {
            return Result.fail(500, "轨迹序列化失败，运输记录未保存");
        }
        try {
            tripMapper.insert(t);
        } catch (Exception e) {
            return Result.fail(500, "运输记录落库失败，请稍后重试");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("id", t.getId());
        out.put("tripNo", t.getTripNo());
        out.put("mileageKm", t.getMileageKm());
        out.put("emissionT", round4(emissionT));
        out.put("pointCount", points.size());
        out.put("status", "IN_TRANSIT");
        return Result.ok(out);
    }

    /** 轨迹里程复算：给定轨迹点（lng,lat）串算总里程（F9 叠加）。 */
    @PostMapping("/mileage")
    public Result<Map<String, Object>> mileage(@RequestBody List<double[]> points) {
        double sum = 0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1);
            double[] b = points.get(i);
            sum += geo.distanceMeters(a[1], a[0], b[1], b[0]);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("points", points.size());
        out.put("distanceM", Math.round(sum));
        out.put("distanceKm", Math.round(sum / 100.0) / 10.0);
        return Result.ok(out);
    }

    /** 逆地理编码：GPS → 中文地址（需高德 Key）。 */
    @GetMapping("/geocode")
    public Result<Map<String, Object>> geocode(@RequestParam double lng, @RequestParam double lat) {
        String addr = geo.geocode(lng, lat);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("lng", lng);
        m.put("lat", lat);
        m.put("address", addr);
        m.put("needKey", addr == null);
        return Result.ok(m);
    }

    /**
     * 手工航点入库（铁路 / 水运 / 航空 / 管道 / 公路通用）。
     * 接受客户端直接提交的航点串 [{lng, lat, name}, ...]，后端用 Haversine 球面距离算总里程，
     * 按运输方式 emission_factor 算 F4 排放。适用于高德不覆盖的跨境海运/国内铁路/管道等场景。
     */
    @PostMapping("/trips/manual")
    public Result<Map<String, Object>> addManualTrip(@RequestBody Map<String, Object> body) {
        String mode = str(body.get("transportMode"), "铁路");
        String plateNo = str(body.get("plateNo"), str(body.get("carrier"), ""));
        String startName = str(body.get("startName"), "");
        String endName = str(body.get("endName"), "");
        if (startName.isBlank() || endName.isBlank()) {
            return Result.fail(400, "请填写起点和终点名称");
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> waypoints = (List<Map<String, Object>>) body.get("waypoints");
        if (waypoints == null || waypoints.size() < 2) {
            return Result.fail(400, "请至少录入 2 个航点");
        }
        double weightT = dbl(body.get("weightT"));
        if (weightT <= 0 || weightT > 5000) {
            return Result.fail(400, "请填写有效的货物载重（0-5000 吨）");
        }

        List<double[]> points = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map<String, Object> wp : waypoints) {
            double lng = dbl(wp.get("lng"));
            double lat = dbl(wp.get("lat"));
            if (!GeoService.validLngLat(lng, lat)) {
                return Result.fail(400, "存在无效航点经纬度：" + wp.get("name"));
            }
            points.add(new double[]{lng, lat});
            names.add(str(wp.get("name"), ""));
        }

        double totalKm = 0;
        for (int i = 1; i < points.size(); i++) {
            totalKm += geo.distanceMeters(
                    points.get(i - 1)[1], points.get(i - 1)[0],
                    points.get(i)[1], points.get(i)[0]) / 1000.0;
        }
        if (totalKm <= 0) {
            return Result.fail(400, "航点间距离过近，请检查坐标");
        }

        double factor = factorForMode(mode);
        double emissionT = weightT * totalKm * factor / 1000.0;

        EntLogisticsTrip t = new EntLogisticsTrip();
        t.setTripNo(IdGen.bizNo("TR"));
        t.setOrgId(SecurityUtils.orgId());
        t.setScFlowId(lng(body.get("scFlowId"), null));
        t.setPlateNo(plateNo.isBlank() ? mode + "-手工" : plateNo);
        t.setTransportMode(mode);
        t.setStartName(startName);
        t.setEndName(endName);
        t.setStatus("IN_TRANSIT");
        t.setStartTime(LocalDateTime.now());
        t.setCreateTime(LocalDateTime.now());
        t.setUpdateTime(LocalDateTime.now());
        t.setStartLng(BigDecimal.valueOf(points.get(0)[0]));
        t.setStartLat(BigDecimal.valueOf(points.get(0)[1]));
        t.setEndLng(BigDecimal.valueOf(points.get(points.size() - 1)[0]));
        t.setEndLat(BigDecimal.valueOf(points.get(points.size() - 1)[1]));
        t.setMileageKm(BigDecimal.valueOf(totalKm).setScale(3, RoundingMode.HALF_UP));

        Map<String, Object> routeJson = new LinkedHashMap<>();
        routeJson.put("points", points);
        routeJson.put("names", names);
        routeJson.put("source", "MANUAL_WAYPOINTS");
        routeJson.put("transportMode", mode);
        routeJson.put("distanceKm", Math.round(totalKm * 100.0) / 100.0);
        routeJson.put("emissionFactor", factor);
        routeJson.put("weightT", weightT);
        routeJson.put("emissionT", round4(emissionT));
        routeJson.put("pointCount", points.size());
        try {
            t.setRouteJson(objectMapper.writeValueAsString(routeJson));
        } catch (Exception e) {
            return Result.fail(500, "轨迹序列化失败，运输记录未保存");
        }
        try {
            tripMapper.insert(t);
        } catch (Exception e) {
            return Result.fail(500, "运输记录落库失败，请稍后重试");
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("id", t.getId());
        out.put("tripNo", t.getTripNo());
        out.put("mode", mode);
        out.put("mileageKm", t.getMileageKm());
        out.put("factor", factor);
        out.put("emissionT", round4(emissionT));
        out.put("pointCount", points.size());
        return Result.ok(out);
    }

    /** 按运输方式取 F4 默认排放因子 kgCO2e/(t·km)。 */
    private double factorForMode(String mode) {
        if (mode == null) return F4_FACTOR_ROAD;
        if (mode.contains("铁路")) return F4_FACTOR_RAIL;
        if (mode.contains("水运") || mode.contains("海运") || mode.contains("内河")) return F4_FACTOR_WATER;
        if (mode.contains("航空") || mode.contains("空运")) return F4_FACTOR_AIR;
        if (mode.contains("管道")) return F4_FACTOR_PIPE;
        if (mode.contains("公路")) return F4_FACTOR_ROAD;
        return F4_FACTOR_ROAD;
    }

    private Map<String, Object> tripView(EntLogisticsTrip t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("tripNo", t.getTripNo());
        m.put("plate", t.getPlateNo());
        m.put("from", t.getStartName());
        m.put("to", t.getEndName());
        m.put("km", t.getMileageKm());
        m.put("status", "ARRIVED".equals(t.getStatus()) ? "已签收" : "在途");
        m.put("statusCode", t.getStatus());
        m.put("transportMode", t.getTransportMode());
        m.put("startLng", t.getStartLng());
        m.put("startLat", t.getStartLat());
        m.put("endLng", t.getEndLng());
        m.put("endLat", t.getEndLat());
        m.put("startTime", t.getStartTime());
        m.put("arriveTime", t.getArriveTime());
        m.put("createTime", t.getCreateTime());

        Object routeObj = new ArrayList<>();
        if (t.getRouteJson() != null && !t.getRouteJson().isBlank()) {
            try {
                routeObj = objectMapper.readValue(t.getRouteJson(), Object.class);
            } catch (Exception ignored) {
                routeObj = new ArrayList<>();
            }
        }
        m.put("route", routeObj);
        if (routeObj instanceof Map<?, ?> rm) {
            m.put("routeSource", rm.get("source"));
            m.put("durationMin", rm.get("durationMin"));
            m.put("weightT", rm.get("weightT"));
            m.put("emissionT", rm.get("emissionT"));
        }
        return m;
    }

    private List<double[]> routePoints(Object obj) {
        List<double[]> out = new ArrayList<>();
        if (obj instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof double[] arr && arr.length >= 2) {
                    out.add(new double[]{arr[0], arr[1]});
                } else if (item instanceof List<?> pair && pair.size() >= 2) {
                    out.add(new double[]{num(pair.get(0)), num(pair.get(1))});
                } else if (item instanceof Map<?, ?> p && p.get("lng") != null && p.get("lat") != null) {
                    out.add(new double[]{num(p.get("lng")), num(p.get("lat"))});
                }
            }
        }
        return out;
    }

    private static double num(Object o) {
        if (o == null) {
            return 0;
        }
        try {
            return Double.parseDouble(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static String str(Object o, String def) {
        if (o == null) {
            return def;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? def : s;
    }

    private static Long lng(Object o, Long def) {
        if (o == null || String.valueOf(o).isBlank()) {
            return def;
        }
        try {
            return Long.parseLong(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double dbl(Object o) {
        try {
            return o == null ? 0 : Double.parseDouble(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
