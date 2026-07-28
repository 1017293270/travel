"use client";

import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useRouter } from "next/navigation";
import type { FeatureCollection } from "geojson";
import { motion, useReducedMotion } from "framer-motion";
import {
  CircleHelp,
  Hand,
  Maximize2,
  Minus,
  Plus,
} from "lucide-react";
import type { City, Province } from "@/lib/api-types";
import {
  MAP_H as H,
  MAP_W as W,
  featureBBox,
  featureToPath,
  fitProjection,
  type ChinaFeature,
} from "@/lib/geo";
import {
  useMapViewport,
  type MapViewport,
} from "@/hooks/useMapViewport";
import MapTutorial, {
  MAP_TUTORIAL_STORAGE_KEY,
  type MapTutorialStep,
} from "@/components/map/MapTutorial";

const FULL_VIEWPORT: MapViewport = [0, 0, W, H];
const MAP_ASPECT = H / W;
const MAX_ZOOM = 8;
const GUIDE_FEATURE_NAME = "四川省";

export default function ChinaMap({
  roomCode,
  provinces,
  cities,
  focusId,
  onFocusChange,
  onUnsupported,
}: {
  roomCode: string;
  provinces: Province[];
  cities: City[];
  focusId: string | null;
  onFocusChange: (id: string | null) => void;
  onUnsupported: (name: string) => void;
}) {
  const router = useRouter();
  const reduce = useReducedMotion();
  const tutorialReplayRef = useRef<HTMLButtonElement>(null);
  const tutorialInitializedRef = useRef(false);

  const [fc, setFc] = useState<FeatureCollection | null>(null);
  const [failed, setFailed] = useState(false);
  const [hovered, setHovered] = useState<string | null>(null);
  const [tutorialOpen, setTutorialOpen] = useState(false);
  const [tutorialStep, setTutorialStep] = useState<MapTutorialStep>(0);
  const clearProvinceFocus = useCallback(
    () => onFocusChange(null),
    [onFocusChange],
  );
  const {
    svgRef,
    viewport,
    zoomPercent,
    markerScale,
    isDragging,
    canZoomIn,
    canZoomOut,
    animateToViewport,
    zoomFromCenter,
    resetViewport,
    isClickSuppressed,
    handlers: viewportHandlers,
  } = useMapViewport({
    width: W,
    height: H,
    maxZoom: MAX_ZOOM,
    enabled: Boolean(fc),
    reducedMotion: Boolean(reduce),
    onResetRequested: clearProvinceFocus,
  });

  const reload = useCallback(() => {
    setFailed(false);
    fetch("/data/china.json")
      .then((response) => {
        if (!response.ok) throw new Error(String(response.status));
        return response.json();
      })
      .then((json: FeatureCollection) => setFc(json))
      .catch(() => setFailed(true));
  }, []);

  useEffect(() => {
    reload();
  }, [reload]);

  const projection = useMemo(() => (fc ? fitProjection(fc) : null), [fc]);
  const supportedByName = useMemo(
    () =>
      new Map(
        provinces.map((province) => [
          province.mapName ?? normalizeMapName(province.name),
          province,
        ]),
      ),
    [provinces],
  );
  const pathByName = useMemo(() => {
    if (!fc || !projection) return new Map<string, string>();
    const paths = new Map<string, string>();
    (fc.features as ChinaFeature[]).forEach((feature) =>
      paths.set(feature.properties.name, featureToPath(feature, projection)),
    );
    return paths;
  }, [fc, projection]);

  const focusProvince = focusId
    ? provinces.find((province) => province.id === focusId)
    : null;
  const guideFeatureName = useMemo(() => {
    if (focusProvince) {
      const focusedName =
        focusProvince.mapName ?? normalizeMapName(focusProvince.name);
      if (pathByName.has(focusedName)) return focusedName;
    }
    if (
      pathByName.has(GUIDE_FEATURE_NAME) &&
      supportedByName.has(GUIDE_FEATURE_NAME)
    ) {
      return GUIDE_FEATURE_NAME;
    }
    return (
      [...supportedByName.keys()].find((name) => pathByName.has(name)) ?? null
    );
  }, [focusProvince, pathByName, supportedByName]);

  useEffect(() => {
    if (!fc || !projection) return;

    let target = FULL_VIEWPORT;
    if (focusProvince) {
      const mapName =
        focusProvince.mapName ?? normalizeMapName(focusProvince.name);
      const feature = (fc.features as ChinaFeature[]).find(
        (item) => item.properties.name === mapName,
      );
      if (feature) target = viewportForFeature(feature, projection);
    }
    animateToViewport(target);
  }, [animateToViewport, fc, focusProvince, projection]);

  useEffect(() => {
    if (!fc || tutorialInitializedRef.current) return;
    tutorialInitializedRef.current = true;
    try {
      if (!window.localStorage.getItem(MAP_TUTORIAL_STORAGE_KEY)) {
        setTutorialOpen(true);
      }
    } catch {
      setTutorialOpen(true);
    }
  }, [fc]);

  const resetToNation = useCallback(() => {
    clearProvinceFocus();
    resetViewport();
  }, [clearProvinceFocus, resetViewport]);

  const storeTutorialCompletion = useCallback(() => {
    try {
      window.localStorage.setItem(
        MAP_TUTORIAL_STORAGE_KEY,
        JSON.stringify({
          state: "completed",
          at: new Date().toISOString(),
        }),
      );
    } catch {
      // The guide still works when storage is disabled.
    }
  }, []);

  const closeTutorial = useCallback(() => {
    storeTutorialCompletion();
    setTutorialOpen(false);
  }, [storeTutorialCompletion]);

  const changeTutorialStep = useCallback((step: MapTutorialStep) => {
    setTutorialStep(step);
  }, []);

  const openTutorial = useCallback(() => {
    setTutorialStep(0);
    setTutorialOpen(true);
  }, []);

  const selectProvince = (
    province: Province | undefined,
    mapName: string,
    isFocus: boolean,
  ) => {
    if (isClickSuppressed()) return;
    if (!province) {
      onUnsupported(mapName);
      return;
    }
    const nextFocus = isFocus ? null : province.id;
    onFocusChange(nextFocus);
    if (tutorialOpen && tutorialStep === 1 && nextFocus) {
      setTutorialStep(2);
    }
  };

  if (!fc && !failed) {
    return (
      <div
        className="flex w-full items-center justify-center rounded-2xl bg-paper-dim"
        style={{ aspectRatio: `${W}/${H}` }}
      >
        <span className="animate-pulse text-[14px] text-ink-faint">
          正在铺开全国地图…
        </span>
      </div>
    );
  }

  if (failed) {
    return (
      <div
        className="flex w-full flex-col items-center justify-center gap-3 rounded-2xl bg-paper-dim"
        style={{ aspectRatio: `${W}/${H}` }}
      >
        <span className="text-[14px] text-ink-faint">地图底图加载失败</span>
        <button
          type="button"
          onClick={reload}
          className="rounded-full border border-line px-4 py-1.5 text-[14px] text-ink-soft"
        >
          重试
        </button>
      </div>
    );
  }

  const guidePath = guideFeatureName
    ? pathByName.get(guideFeatureName)
    : undefined;

  return (
    <div
      className="relative w-full min-w-0 overflow-hidden rounded-2xl bg-paper-dim"
      style={{ aspectRatio: `${W}/${H}` }}
      data-testid="china-map"
    >
      <svg
        ref={svgRef}
        viewBox={viewport.join(" ")}
        preserveAspectRatio="xMidYMid meet"
        className={`block h-full w-full select-none ${
          isDragging ? "cursor-grabbing" : "cursor-grab"
        }`}
        role="group"
        tabIndex={0}
        aria-label={`中国省市旅行地图，当前缩放 ${zoomPercent}%`}
        style={{ touchAction: "pan-y" }}
        {...viewportHandlers}
      >
        {(fc!.features as ChinaFeature[]).map((feature) => {
          const name = feature.properties.name;
          if (!name) return null;
          const province = supportedByName.get(name);
          const isFocus = province?.id === focusId;
          const path = pathByName.get(name);
          if (!path) return null;
          return (
            <path
              key={name}
              d={path}
              role="button"
              tabIndex={0}
              aria-label={`查看${province?.name ?? name}`}
              onClick={() => selectProvince(province, name, isFocus)}
              onKeyDown={(event) => {
                if (event.key !== "Enter" && event.key !== " ") return;
                event.preventDefault();
                selectProvince(province, name, isFocus);
              }}
              onMouseEnter={() => setHovered(name)}
              onMouseLeave={() => setHovered(null)}
              fill={
                isFocus
                  ? "#2E4A45"
                  : hovered === name
                    ? "#D9E1D6"
                    : province
                      ? "#E2E6DC"
                      : "#EEEDE7"
              }
              stroke="#FAFAF8"
              strokeWidth={1}
              className="cursor-pointer outline-none focus-visible:stroke-seal focus-visible:stroke-[2px]"
              style={{
                transition: "fill 200ms ease",
                vectorEffect: "non-scaling-stroke",
              }}
            />
          );
        })}

        {tutorialOpen && tutorialStep === 1 && guidePath && (
          <motion.path
            d={guidePath}
            fill="transparent"
            stroke="#C2402A"
            strokeWidth={2.4}
            vectorEffect="non-scaling-stroke"
            pointerEvents="none"
            initial={reduce ? false : { opacity: 0.25 }}
            animate={
              reduce ? { opacity: 0.85 } : { opacity: [0.25, 0.9, 0.35] }
            }
            transition={
              reduce
                ? { duration: 0 }
                : { duration: 1.35, repeat: 1, ease: "easeInOut" }
            }
          />
        )}

        {focusId && projection && (
          <motion.g
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            transition={{ delay: reduce ? 0 : 0.4, duration: 0.3 }}
          >
            {cities.map((city) => {
              if (
                typeof city.longitude !== "number" ||
                typeof city.latitude !== "number"
              ) {
                return null;
              }
              const point = projection([city.longitude, city.latitude]);
              if (!point) return null;
              return (
                <g
                  key={city.id}
                  transform={`translate(${point[0]},${point[1]}) scale(${markerScale})`}
                  role="link"
                  tabIndex={0}
                  aria-label={`查看${city.name}`}
                  className="cursor-pointer"
                  onClick={(event) => {
                    if (isClickSuppressed()) return;
                    event.stopPropagation();
                    router.push(`/room/${roomCode}/city/${city.id}`);
                  }}
                  onKeyDown={(event) => {
                    if (event.key === "Enter" || event.key === " ") {
                      event.preventDefault();
                      router.push(`/room/${roomCode}/city/${city.id}`);
                    }
                  }}
                >
                  <circle r={15} fill="transparent" />
                  <circle
                    r={5}
                    fill="#C2402A"
                    stroke="#FAFAF8"
                    strokeWidth={1.5}
                  />
                  <text
                    x={10}
                    dy={4}
                    fontSize={14}
                    fill="#20292B"
                    stroke="#FAFAF8"
                    strokeWidth={3}
                    paintOrder="stroke"
                    className="font-serif"
                  >
                    {city.name}
                  </text>
                </g>
              );
            })}
          </motion.g>
        )}
      </svg>

      <div className="absolute right-3 top-3 z-10 flex flex-col overflow-hidden rounded-xl border border-white/70 bg-paper/90 shadow-card backdrop-blur-xl sm:right-4 sm:top-4">
        <button
          type="button"
          onClick={() => zoomFromCenter(0.72)}
          disabled={!canZoomIn}
          className="flex h-10 w-10 items-center justify-center text-ink-soft transition-colors hover:bg-paper-dim hover:text-ink disabled:cursor-not-allowed disabled:opacity-35"
          aria-label="放大地图"
          title="放大地图"
          data-testid="map-zoom-in"
        >
          <Plus size={16} />
        </button>
        <span
          className="border-y border-line py-1 text-center text-[10px] tabular-nums text-ink-faint"
          aria-hidden="true"
        >
          {zoomPercent}%
        </span>
        <button
          type="button"
          onClick={() => zoomFromCenter(1.38)}
          disabled={!canZoomOut}
          className="flex h-10 w-10 items-center justify-center text-ink-soft transition-colors hover:bg-paper-dim hover:text-ink disabled:cursor-not-allowed disabled:opacity-35"
          aria-label="缩小地图"
          title="缩小地图"
          data-testid="map-zoom-out"
        >
          <Minus size={16} />
        </button>
        <button
          type="button"
          onClick={resetToNation}
          className="flex h-10 w-10 items-center justify-center border-t border-line text-ink-soft transition-colors hover:bg-paper-dim hover:text-ink"
          aria-label="显示全国地图"
          title="显示全国地图"
          data-testid="map-reset"
        >
          <Maximize2 size={15} />
        </button>
      </div>

      <button
        ref={tutorialReplayRef}
        type="button"
        onClick={openTutorial}
        className="absolute bottom-3 left-3 z-10 inline-flex min-h-11 items-center gap-1.5 rounded-full border border-white/70 bg-paper/90 px-3.5 text-[12px] text-ink-soft shadow-card backdrop-blur-xl transition-colors hover:bg-paper hover:text-ink sm:bottom-4 sm:left-4"
        aria-label="重新查看地图使用指南"
        data-testid="map-tutorial-replay"
      >
        <CircleHelp size={15} />
        地图用法
      </button>

      {!tutorialOpen && (
        <div className="pointer-events-none absolute bottom-3 right-3 hidden items-center gap-1.5 rounded-full bg-paper/75 px-3 py-2 text-[11px] text-ink-faint backdrop-blur sm:flex">
          <Hand size={13} />
          拖动 · 滚轮缩放
        </div>
      )}

      {focusId && (
        <button
          type="button"
          onClick={resetToNation}
          className="absolute left-3 top-3 z-10 rounded-full border border-white/70 bg-paper/90 px-4 py-2 text-[13px] text-ink-soft shadow-card backdrop-blur-xl transition-colors hover:bg-paper hover:text-ink sm:left-4 sm:top-4"
        >
          返回全国
        </button>
      )}

      <MapTutorial
        open={tutorialOpen}
        step={tutorialStep}
        reducedMotion={Boolean(reduce)}
        onStepChange={changeTutorialStep}
        onDismiss={closeTutorial}
        onComplete={closeTutorial}
        returnFocusRef={tutorialReplayRef}
      />
    </div>
  );
}

function viewportForFeature(
  feature: ChinaFeature,
  projection: NonNullable<ReturnType<typeof fitProjection>>,
): MapViewport {
  const [[x0, y0], [x1, y1]] = featureBBox(feature, projection);
  const featureWidth = Math.max(1, x1 - x0);
  const featureHeight = Math.max(1, y1 - y0);
  const paddedWidth = featureWidth * 1.36 + 48;
  const paddedHeight = featureHeight * 1.36 + 48;
  const width = Math.max(paddedWidth, paddedHeight / MAP_ASPECT);
  const height = width * MAP_ASPECT;
  return [
    (x0 + x1) / 2 - width / 2,
    (y0 + y1) / 2 - height / 2,
    width,
    height,
  ];
}

function normalizeMapName(name: string) {
  if (/[省市区]$/.test(name)) return name;
  const autonomous: Record<string, string> = {
    广西: "广西壮族自治区",
    宁夏: "宁夏回族自治区",
    新疆: "新疆维吾尔自治区",
    西藏: "西藏自治区",
    内蒙古: "内蒙古自治区",
    香港: "香港特别行政区",
    澳门: "澳门特别行政区",
  };
  return autonomous[name] ?? `${name}省`;
}
