package com.qnct.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 位置服务：F9 Haversine 判距 + 高德 Web 服务（逆地理编码 / 驾车路径规划）。
 * 未填 AMAP_WEB_KEY 时 geocode / drivingRoute 返回 null，前端仅展示经纬度或提示。
 */
@Service
public class GeoService {

    @Value("${app.amap.web-key:}")
    private String amapKey;

    /** F9：Haversine 球面距离（米） */
    public double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    /** 打卡判定：距离小于允许半径即通过 */
    public boolean withinRadius(double lat1, double lng1, double lat2, double lng2, double radiusMeters) {
        return distanceMeters(lat1, lng1, lat2, lng2) <= radiusMeters;
    }

    /**
     * 高德逆地理编码（Web 服务 API）【此处需填入API Key】
     * 申请：https://console.amap.com/ → 应用管理 → 添加 Key → Web服务
     */
    public String geocode(double lng, double lat) {
        if (amapKey == null || amapKey.isBlank()) {
            return null;
        }
        try {
            @SuppressWarnings("unchecked")
            var map = (java.util.Map<String, Object>) RestClient.create("https://restapi.amap.com")
                    .get().uri("/v3/geocode/regeo?key=" + amapKey
                            + "&location=" + lng + "," + lat + "&extensions=base")
                    .retrieve().body(java.util.Map.class);
            if (map == null || !"1".equals(String.valueOf(map.get("status")))) {
                return null;
            }
            var regeo = (java.util.Map<String, Object>) map.get("regeocode");
            return regeo == null ? null : String.valueOf(regeo.get("formatted_address"));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 高德驾车路径规划（真实道路，Web 服务 API）。
     * 返回 points / distanceKm / durationMin / steps / source；不可用时返回 null。
     * 轨迹点直接来自高德 steps[].polyline，是真实道路折线，而非两点直线或贝塞尔曲线。
     *
     * strategy 取值（高德 v3 驾车）：
     * 0 速度优先、1 费用优先、2 距离优先、3 不走快速路、4 躲避拥堵、
     * 5 多策略、6 不走高速、7 不走高速且避免收费、8 躲避拥堵且避免收费、
     * 9 躲避拥堵且不走高速、10 躲避拥堵且不走高速且避免收费。
     */
    public Map<String, Object> drivingRoute(double fromLng, double fromLat, double toLng, double toLat) {
        return drivingRoute(fromLng, fromLat, toLng, toLat, 0);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> drivingRoute(double fromLng, double fromLat, double toLng, double toLat, int strategy) {
        if (amapKey == null || amapKey.isBlank()) {
            return null;
        }
        if (!validLngLat(fromLng, fromLat) || !validLngLat(toLng, toLat)) {
            return null;
        }
        try {
            int safeStrategy = Math.max(0, Math.min(10, strategy));
            String uri = "/v3/direction/driving?key=" + amapKey
                    + "&origin=" + fromLng + "," + fromLat
                    + "&destination=" + toLng + "," + toLat
                    + "&extensions=all&strategy=" + safeStrategy;
            Map<String, Object> map = (Map<String, Object>) RestClient.create("https://restapi.amap.com")
                    .get().uri(uri).retrieve().body(Map.class);
            if (map == null || !"1".equals(String.valueOf(map.get("status")))) {
                return null;
            }
            Map<String, Object> route = (Map<String, Object>) map.get("route");
            if (route == null) {
                return null;
            }
            List<?> paths = (List<?>) route.get("paths");
            if (paths == null || paths.isEmpty()) {
                return null;
            }
            Map<String, Object> path = (Map<String, Object>) paths.get(0);
            double distanceM = num(path.get("distance"));
            double durationSec = num(path.get("duration"));
            List<double[]> points = new ArrayList<>();
            int stepCount = 0;
            Object stepsObj = path.get("steps");
            if (stepsObj instanceof List<?> steps) {
                stepCount = steps.size();
                for (Object so : steps) {
                    if (!(so instanceof Map<?, ?> step)) {
                        continue;
                    }
                    Object polyObj = step.get("polyline");
                    if (polyObj == null) {
                        continue;
                    }
                    String poly = String.valueOf(polyObj);
                    if (poly.isBlank() || "null".equals(poly) || "false".equals(poly)) {
                        continue;
                    }
                    for (String seg : poly.split(";")) {
                        String[] ll = seg.split(",");
                        if (ll.length < 2) {
                            continue;
                        }
                        double lng = num(ll[0]);
                        double lat = num(ll[1]);
                        if (!validLngLat(lng, lat)) {
                            continue;
                        }
                        if (points.isEmpty()) {
                            points.add(new double[]{lng, lat});
                        } else {
                            double[] last = points.get(points.size() - 1);
                            if (Math.abs(last[0] - lng) > 1e-7 || Math.abs(last[1] - lat) > 1e-7) {
                                points.add(new double[]{lng, lat});
                            }
                        }
                    }
                }
            }
            if (points.size() < 2 || distanceM <= 0) {
                return null;
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("points", points);
            out.put("distanceKm", Math.round(distanceM / 10.0) / 100.0);
            out.put("durationSec", Math.round(durationSec));
            out.put("durationMin", Math.round(durationSec / 60.0));
            out.put("steps", stepCount);
            out.put("strategy", safeStrategy);
            out.put("source", "amap-driving");
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** 经纬度合法性校验（避免把 (0,0) 或空值送到高德）。 */
    public static boolean validLngLat(double lng, double lat) {
        return lng >= -180 && lng <= 180 && lat >= -90 && lat <= 90
                && !(Math.abs(lng) < 1e-9 && Math.abs(lat) < 1e-9);
    }

    /** 高德驾车仅覆盖中国境内道路；跨境/海运不能伪装成驾车路线。 */
    public static boolean withinChinaRoadNetwork(double lng, double lat) {
        return lng >= 73.0 && lng <= 135.5 && lat >= 3.0 && lat <= 54.0;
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
}