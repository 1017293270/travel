"use client";

import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type MouseEvent as ReactMouseEvent,
  type PointerEvent as ReactPointerEvent,
  type RefObject,
} from "react";
import { animate } from "framer-motion";
import { EASE } from "@/lib/motion";

export type MapViewport = [number, number, number, number];

type PointerPoint = { x: number; y: number };
type DragStart = {
  pointerId: number;
  point: PointerPoint;
  viewport: MapViewport;
};
type PinchStart = {
  distance: number;
  anchor: PointerPoint;
  viewport: MapViewport;
};

export function useMapViewport({
  width,
  height,
  maxZoom = 8,
  enabled,
  reducedMotion,
  onResetRequested,
}: {
  width: number;
  height: number;
  maxZoom?: number;
  enabled: boolean;
  reducedMotion: boolean;
  onResetRequested?: () => void;
}) {
  const fullViewport = useMemo<MapViewport>(
    () => [0, 0, width, height],
    [height, width],
  );
  const mapAspect = height / width;
  const minViewportWidth = width / maxZoom;
  const svgRef = useRef<SVGSVGElement>(null);
  const viewportAnimationRef = useRef<{ stop: () => void } | null>(null);
  const pointersRef = useRef(new Map<number, PointerPoint>());
  const dragStartRef = useRef<DragStart | null>(null);
  const pinchStartRef = useRef<PinchStart | null>(null);
  const didGestureRef = useRef(false);
  const suppressClickRef = useRef(false);
  const suppressClickTimerRef = useRef<number | null>(null);

  const [viewport, setViewport] = useState<MapViewport>(fullViewport);
  const viewportRef = useRef(viewport);
  const [isDragging, setIsDragging] = useState(false);

  const resetGestureState = useCallback(() => {
    pointersRef.current.clear();
    dragStartRef.current = null;
    pinchStartRef.current = null;
    didGestureRef.current = false;
    suppressClickRef.current = false;
    setIsDragging(false);
  }, []);

  const clampViewport = useCallback(
    (next: MapViewport): MapViewport => {
      const nextWidth = clamp(next[2], minViewportWidth, width);
      const nextHeight = nextWidth * mapAspect;
      return [
        clamp(next[0], 0, Math.max(0, width - nextWidth)),
        clamp(next[1], 0, Math.max(0, height - nextHeight)),
        nextWidth,
        nextHeight,
      ];
    },
    [height, mapAspect, minViewportWidth, width],
  );

  const commitViewport = useCallback(
    (next: MapViewport) => {
      const clamped = clampViewport(next);
      viewportRef.current = clamped;
      setViewport(clamped);
    },
    [clampViewport],
  );

  const animateToViewport = useCallback(
    (next: MapViewport, duration = 0.8) => {
      const target = clampViewport(next);
      viewportAnimationRef.current?.stop();

      if (reducedMotion) {
        commitViewport(target);
        return;
      }

      const from = viewportRef.current;
      const controls = animate(0, 1, {
        duration,
        ease: EASE,
        onUpdate: (progress) => {
          const current = from.map(
            (value, index) => value + (target[index] - value) * progress,
          ) as MapViewport;
          commitViewport(current);
        },
      });
      viewportAnimationRef.current = controls;
    },
    [clampViewport, commitViewport, reducedMotion],
  );

  const zoomAt = useCallback(
    (clientX: number, clientY: number, factor: number) => {
      const svg = svgRef.current;
      if (!svg) return;
      const rect = svg.getBoundingClientRect();
      if (!rect.width || !rect.height) return;

      const current = viewportRef.current;
      const nextWidth = clamp(
        current[2] * factor,
        minViewportWidth,
        width,
      );
      const nextHeight = nextWidth * mapAspect;
      const fractionX = clamp((clientX - rect.left) / rect.width, 0, 1);
      const fractionY = clamp((clientY - rect.top) / rect.height, 0, 1);
      const mapX = current[0] + fractionX * current[2];
      const mapY = current[1] + fractionY * current[3];

      viewportAnimationRef.current?.stop();
      commitViewport([
        mapX - fractionX * nextWidth,
        mapY - fractionY * nextHeight,
        nextWidth,
        nextHeight,
      ]);
    },
    [commitViewport, mapAspect, minViewportWidth, width],
  );

  const zoomFromCenter = useCallback(
    (factor: number) => {
      const rect = svgRef.current?.getBoundingClientRect();
      if (!rect) return;
      zoomAt(rect.left + rect.width / 2, rect.top + rect.height / 2, factor);
    },
    [zoomAt],
  );

  const panBy = useCallback(
    (xRatio: number, yRatio: number) => {
      const current = viewportRef.current;
      viewportAnimationRef.current?.stop();
      commitViewport([
        current[0] + current[2] * xRatio,
        current[1] + current[3] * yRatio,
        current[2],
        current[3],
      ]);
    },
    [commitViewport],
  );

  const resetViewport = useCallback(
    (duration = 0.75) => animateToViewport(fullViewport, duration),
    [animateToViewport, fullViewport],
  );

  useEffect(() => {
    const svg = svgRef.current;
    if (!svg || !enabled) return;
    const handleNativeWheel = (event: WheelEvent) => {
      const delta = clamp(event.deltaY, -120, 120);
      const currentWidth = viewportRef.current[2];
      const canConsume =
        delta < 0
          ? currentWidth > minViewportWidth + 0.01
          : currentWidth < width - 0.01;
      if (!canConsume) return;
      event.preventDefault();
      zoomAt(event.clientX, event.clientY, Math.exp(delta * 0.003));
    };
    svg.addEventListener("wheel", handleNativeWheel, { passive: false });
    return () => svg.removeEventListener("wheel", handleNativeWheel);
  }, [enabled, minViewportWidth, width, zoomAt]);

  useEffect(() => {
    window.addEventListener("blur", resetGestureState);
    return () => window.removeEventListener("blur", resetGestureState);
  }, [resetGestureState]);

  useEffect(
    () => () => {
      viewportAnimationRef.current?.stop();
      if (suppressClickTimerRef.current !== null) {
        window.clearTimeout(suppressClickTimerRef.current);
      }
    },
    [],
  );

  const handleDoubleClick = useCallback(
    (event: ReactMouseEvent<SVGSVGElement>) => {
      event.preventDefault();
      zoomAt(event.clientX, event.clientY, 0.68);
    },
    [zoomAt],
  );

  const handleKeyDown = useCallback(
    (event: ReactKeyboardEvent<SVGSVGElement>) => {
      if (event.target !== event.currentTarget) return;
      if (event.key === "+" || event.key === "=") {
        event.preventDefault();
        zoomFromCenter(0.72);
      } else if (event.key === "-") {
        event.preventDefault();
        zoomFromCenter(1.38);
      } else if (event.key === "0" || event.key === "Home") {
        event.preventDefault();
        onResetRequested?.();
        resetViewport();
      } else if (event.key === "ArrowLeft") {
        event.preventDefault();
        panBy(-0.12, 0);
      } else if (event.key === "ArrowRight") {
        event.preventDefault();
        panBy(0.12, 0);
      } else if (event.key === "ArrowUp") {
        event.preventDefault();
        panBy(0, -0.12);
      } else if (event.key === "ArrowDown") {
        event.preventDefault();
        panBy(0, 0.12);
      }
    },
    [onResetRequested, panBy, resetViewport, zoomFromCenter],
  );

  const startPinch = useCallback(
    (rect: DOMRect) => {
      const points = [...pointersRef.current.values()].slice(0, 2);
      if (points.length < 2 || !rect.width || !rect.height) return;
      const current = viewportRef.current;
      const midpoint = pointerMidpoint(points[0], points[1]);
      const fractionX = clamp((midpoint.x - rect.left) / rect.width, 0, 1);
      const fractionY = clamp((midpoint.y - rect.top) / rect.height, 0, 1);
      pinchStartRef.current = {
        distance: pointerDistance(points[0], points[1]),
        anchor: {
          x: current[0] + fractionX * current[2],
          y: current[1] + fractionY * current[3],
        },
        viewport: current,
      };
      dragStartRef.current = null;
    },
    [],
  );

  const handlePointerDown = useCallback(
    (event: ReactPointerEvent<SVGSVGElement>) => {
      if (event.pointerType === "mouse" && event.button !== 0) return;

      viewportAnimationRef.current?.stop();
      if (pointersRef.current.size === 0) {
        didGestureRef.current = false;
      }
      const point = { x: event.clientX, y: event.clientY };
      pointersRef.current.set(event.pointerId, point);

      if (pointersRef.current.size === 1) {
        dragStartRef.current = {
          pointerId: event.pointerId,
          point,
          viewport: viewportRef.current,
        };
        pinchStartRef.current = null;
        return;
      }

      for (const pointerId of pointersRef.current.keys()) {
        try {
          event.currentTarget.setPointerCapture(pointerId);
        } catch {
          // A browser may already own one pointer in the gesture.
        }
      }
      startPinch(event.currentTarget.getBoundingClientRect());
    },
    [startPinch],
  );

  const handlePointerMove = useCallback(
    (event: ReactPointerEvent<SVGSVGElement>) => {
      if (!pointersRef.current.has(event.pointerId)) return;
      pointersRef.current.set(event.pointerId, {
        x: event.clientX,
        y: event.clientY,
      });

      if (pointersRef.current.size >= 2 && pinchStartRef.current) {
        event.preventDefault();
        const points = [...pointersRef.current.values()].slice(0, 2);
        const distance = pointerDistance(points[0], points[1]);
        if (distance < 1) return;

        const midpoint = pointerMidpoint(points[0], points[1]);
        const rect = event.currentTarget.getBoundingClientRect();
        const pinch = pinchStartRef.current;
        const nextWidth = clamp(
          pinch.viewport[2] * (pinch.distance / distance),
          minViewportWidth,
          width,
        );
        const nextHeight = nextWidth * mapAspect;
        const fractionX = clamp((midpoint.x - rect.left) / rect.width, 0, 1);
        const fractionY = clamp((midpoint.y - rect.top) / rect.height, 0, 1);

        didGestureRef.current = true;
        setIsDragging(true);
        commitViewport([
          pinch.anchor.x - fractionX * nextWidth,
          pinch.anchor.y - fractionY * nextHeight,
          nextWidth,
          nextHeight,
        ]);
        return;
      }

      if (event.pointerType === "touch") return;

      const drag = dragStartRef.current;
      if (!drag || drag.pointerId !== event.pointerId) return;
      const deltaX = event.clientX - drag.point.x;
      const deltaY = event.clientY - drag.point.y;
      if (!didGestureRef.current && Math.hypot(deltaX, deltaY) < 4) return;

      event.preventDefault();
      const rect = event.currentTarget.getBoundingClientRect();
      if (!didGestureRef.current) {
        try {
          event.currentTarget.setPointerCapture(event.pointerId);
        } catch {
          // The pointer may have left the surface between move events.
        }
      }
      didGestureRef.current = true;
      setIsDragging(true);
      commitViewport([
        drag.viewport[0] - (deltaX / rect.width) * drag.viewport[2],
        drag.viewport[1] - (deltaY / rect.height) * drag.viewport[3],
        drag.viewport[2],
        drag.viewport[3],
      ]);
    },
    [commitViewport, mapAspect, minViewportWidth, width],
  );

  const finishPointer = useCallback(
    (event: ReactPointerEvent<SVGSVGElement>) => {
      pointersRef.current.delete(event.pointerId);
      try {
        if (event.currentTarget.hasPointerCapture(event.pointerId)) {
          event.currentTarget.releasePointerCapture(event.pointerId);
        }
      } catch {
        // Pointer capture may already have been released by the browser.
      }

      if (didGestureRef.current) {
        suppressClickRef.current = true;
        if (suppressClickTimerRef.current !== null) {
          window.clearTimeout(suppressClickTimerRef.current);
        }
        suppressClickTimerRef.current = window.setTimeout(() => {
          suppressClickRef.current = false;
        }, 0);
      }

      if (pointersRef.current.size >= 2) {
        startPinch(event.currentTarget.getBoundingClientRect());
        return;
      }

      pinchStartRef.current = null;
      const remaining = [...pointersRef.current.entries()][0];
      if (remaining) {
        dragStartRef.current = {
          pointerId: remaining[0],
          point: remaining[1],
          viewport: viewportRef.current,
        };
      } else {
        dragStartRef.current = null;
        setIsDragging(false);
        didGestureRef.current = false;
      }
    },
    [startPinch],
  );

  const isClickSuppressed = useCallback(
    () => suppressClickRef.current,
    [],
  );

  const handleLostPointerCapture = useCallback(
    (event: ReactPointerEvent<SVGSVGElement>) => {
      if (!pointersRef.current.has(event.pointerId)) return;
      resetGestureState();
    },
    [resetGestureState],
  );

  const zoomLevel = width / viewport[2];

  return {
    svgRef: svgRef as RefObject<SVGSVGElement>,
    viewport,
    zoomLevel,
    zoomPercent: Math.round(zoomLevel * 100),
    markerScale: 1 / zoomLevel,
    isDragging,
    canZoomIn: zoomLevel < maxZoom - 0.01,
    canZoomOut: zoomLevel > 1.01,
    animateToViewport,
    zoomFromCenter,
    resetViewport,
    isClickSuppressed,
    handlers: {
      onDoubleClick: handleDoubleClick,
      onKeyDown: handleKeyDown,
      onPointerDown: handlePointerDown,
      onPointerMove: handlePointerMove,
      onPointerUp: finishPointer,
      onPointerCancel: finishPointer,
      onLostPointerCapture: handleLostPointerCapture,
    },
  };
}

function pointerDistance(a: PointerPoint, b: PointerPoint) {
  return Math.hypot(a.x - b.x, a.y - b.y);
}

function pointerMidpoint(a: PointerPoint, b: PointerPoint): PointerPoint {
  return { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
}

function clamp(value: number, min: number, max: number) {
  return Math.min(max, Math.max(min, value));
}
