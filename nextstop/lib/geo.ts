import { geoMercator } from "d3-geo";
import type { GeoProjection } from "d3-geo";
import type { Feature, FeatureCollection, Geometry, Position } from "geojson";

export const MAP_W = 760;
export const MAP_H = 580;

export type ChinaFeature = Feature<Geometry, { name: string; center?: [number, number] }>;

// datav 的 GeoJSON 环方向与 d3 的球面填充规则相反，直接投影成平面路径最稳
function ringToPath(ring: Position[], proj: GeoProjection) {
  return (
    ring
      .map((p, i) => {
        const [x, y] = proj(p as [number, number])!;
        return `${i === 0 ? "M" : "L"}${x.toFixed(1)} ${y.toFixed(1)}`;
      })
      .join("") + "Z"
  );
}

export function featureToPath(f: ChinaFeature, proj: GeoProjection) {
  const g = f.geometry;
  if (g.type === "Polygon") return g.coordinates.map((r) => ringToPath(r, proj)).join("");
  if (g.type === "MultiPolygon")
    return g.coordinates.map((poly) => poly.map((r) => ringToPath(r, proj)).join("")).join("");
  return "";
}

function walkCoords(
  f: Feature<Geometry, unknown>,
  proj: GeoProjection,
  visit: (x: number, y: number) => void,
) {
  const walk = (a: Position[] | Position[][]) => {
    if (typeof a[0][0] === "number") {
      (a as Position[]).forEach((p) => {
        const pt = proj(p as [number, number]);
        if (pt) visit(pt[0], pt[1]);
      });
    } else (a as Position[][]).forEach(walk);
  };
  const g = f.geometry;
  if (g.type === "Polygon") walk(g.coordinates);
  else if (g.type === "MultiPolygon") g.coordinates.forEach((poly) => walk(poly));
}

export function featureBBox(f: ChinaFeature, proj: GeoProjection) {
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  walkCoords(f, proj, (x, y) => {
    x0 = Math.min(x0, x); y0 = Math.min(y0, y);
    x1 = Math.max(x1, x); y1 = Math.max(y1, y);
  });
  return [[x0, y0], [x1, y1]] as [[number, number], [number, number]];
}

// fitSize 依赖球面包围盒，会被环方向问题带偏；改为平面手动适配
export function fitProjection(fc: FeatureCollection) {
  const raw = geoMercator().scale(1).translate([0, 0]);
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  fc.features.forEach((f) =>
    walkCoords(f as Feature<Geometry, unknown>, raw, (x, y) => {
      x0 = Math.min(x0, x); y0 = Math.min(y0, y);
      x1 = Math.max(x1, x); y1 = Math.max(y1, y);
    }),
  );
  const s = Math.min(MAP_W / (x1 - x0), MAP_H / (y1 - y0)) * 0.94;
  return geoMercator()
    .scale(s)
    .translate([(MAP_W - s * (x0 + x1)) / 2, (MAP_H - s * (y0 + y1)) / 2]);
}
