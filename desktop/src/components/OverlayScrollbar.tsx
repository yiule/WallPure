import { useCallback, useEffect, useRef } from "react";

interface OverlayScrollbarProps {
  scrollRef: React.RefObject<HTMLDivElement | null>;
  topOffset?: number;
  contentDep?: number;
}

const MIN_THUMB_HEIGHT = 32;
const EDGE_REVEAL_PX = 14;
const HIDE_DELAY_MS = 900;

export function OverlayScrollbar({
  scrollRef,
  topOffset = 4,
  contentDep = 0,
}: OverlayScrollbarProps) {
  const trackRef = useRef<HTMLDivElement>(null);
  const thumbRef = useRef<HTMLDivElement>(null);
  const hideTimerRef = useRef<number | null>(null);
  const rafRef = useRef<number | null>(null);
  const draggingRef = useRef<{ startY: number; startScrollTop: number } | null>(null);
  const hoveringEdgeRef = useRef(false);
  const scrollableRef = useRef(false);

  const clearHideTimer = useCallback(() => {
    if (hideTimerRef.current !== null) {
      window.clearTimeout(hideTimerRef.current);
      hideTimerRef.current = null;
    }
  }, []);

  const setVisible = useCallback((visible: boolean) => {
    const track = trackRef.current;
    if (!track) return;
    track.classList.toggle("visible", visible && scrollableRef.current);
  }, []);

  const scheduleHide = useCallback(() => {
    clearHideTimer();
    hideTimerRef.current = window.setTimeout(() => {
      if (!draggingRef.current && !hoveringEdgeRef.current) {
        setVisible(false);
      }
    }, HIDE_DELAY_MS);
  }, [clearHideTimer, setVisible]);

  const updateThumb = useCallback(() => {
    const el = scrollRef.current;
    const track = trackRef.current;
    const thumb = thumbRef.current;
    if (!el || !track || !thumb) return;

    const { scrollHeight, clientHeight, scrollTop } = el;
    const maxScroll = scrollHeight - clientHeight;
    if (maxScroll <= 2) {
      scrollableRef.current = false;
      track.classList.remove("visible", "dragging");
      thumb.style.height = "0px";
      thumb.style.transform = "translateY(0px)";
      return;
    }

    scrollableRef.current = true;
    const trackHeight = track.clientHeight;
    if (trackHeight <= 0) return;

    const ratio = clientHeight / scrollHeight;
    const thumbHeight = Math.max(MIN_THUMB_HEIGHT, Math.round(trackHeight * ratio));
    const maxThumbTop = Math.max(0, trackHeight - thumbHeight);
    const thumbTop = (scrollTop / maxScroll) * maxThumbTop;

    thumb.style.height = `${thumbHeight}px`;
    thumb.style.transform = `translateY(${thumbTop}px)`;
  }, [scrollRef]);

  const requestUpdate = useCallback(() => {
    if (rafRef.current !== null) return;
    rafRef.current = window.requestAnimationFrame(() => {
      rafRef.current = null;
      updateThumb();
    });
  }, [updateThumb]);

  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;

    requestUpdate();

    const onScroll = () => {
      requestUpdate();
      if (scrollableRef.current) {
        setVisible(true);
        scheduleHide();
      }
    };

    const onWindowMouseMove = (e: MouseEvent) => {
      if (draggingRef.current) {
        const track = trackRef.current;
        const thumb = thumbRef.current;
        if (!track || !thumb) return;
        const maxScroll = el.scrollHeight - el.clientHeight;
        const maxThumbTop = Math.max(1, track.clientHeight - thumb.offsetHeight);
        const deltaY = e.clientY - draggingRef.current.startY;
        const nextTop = draggingRef.current.startScrollTop + (deltaY / maxThumbTop) * maxScroll;
        el.scrollTop = Math.max(0, Math.min(maxScroll, nextTop));
        return;
      }

      const rect = el.getBoundingClientRect();
      const nearRightEdge =
        window.innerWidth - e.clientX <= EDGE_REVEAL_PX ||
        (e.clientX >= rect.right - EDGE_REVEAL_PX && e.clientX <= rect.right + 4);
      const withinY = e.clientY >= rect.top && e.clientY <= rect.bottom;
      const shouldHover = nearRightEdge && withinY && scrollableRef.current;

      if (shouldHover !== hoveringEdgeRef.current) {
        hoveringEdgeRef.current = shouldHover;
        if (shouldHover) {
          clearHideTimer();
          setVisible(true);
        } else {
          scheduleHide();
        }
      }
    };

    const onWindowMouseUp = () => {
      if (!draggingRef.current) return;
      draggingRef.current = null;
      trackRef.current?.classList.remove("dragging");
      scheduleHide();
    };

    const ro = new ResizeObserver(() => {
      requestUpdate();
    });
    ro.observe(el);
    if (el.firstElementChild) {
      ro.observe(el.firstElementChild);
    }

    el.addEventListener("scroll", onScroll, { passive: true });
    window.addEventListener("mousemove", onWindowMouseMove, { passive: true });
    window.addEventListener("mouseup", onWindowMouseUp);

    return () => {
      el.removeEventListener("scroll", onScroll);
      window.removeEventListener("mousemove", onWindowMouseMove);
      window.removeEventListener("mouseup", onWindowMouseUp);
      ro.disconnect();
      clearHideTimer();
      if (rafRef.current !== null) {
        window.cancelAnimationFrame(rafRef.current);
        rafRef.current = null;
      }
    };
  }, [scrollRef, requestUpdate, setVisible, scheduleHide, clearHideTimer]);

  useEffect(() => {
    requestUpdate();
  }, [contentDep, topOffset, requestUpdate]);

  const handleTrackMouseDown = (e: React.MouseEvent<HTMLDivElement>) => {
    const el = scrollRef.current;
    const track = trackRef.current;
    const thumb = thumbRef.current;
    if (!el || !track || !thumb || !scrollableRef.current) return;
    if (e.target === thumb) return;

    e.preventDefault();
    const rect = track.getBoundingClientRect();
    const clickY = e.clientY - rect.top;
    const thumbHeight = thumb.offsetHeight;
    const maxThumbTop = Math.max(1, track.clientHeight - thumbHeight);
    const ratio = Math.max(0, Math.min(1, (clickY - thumbHeight / 2) / maxThumbTop));
    el.scrollTop = ratio * (el.scrollHeight - el.clientHeight);
    setVisible(true);
    scheduleHide();
  };

  const handleThumbMouseDown = (e: React.MouseEvent<HTMLDivElement>) => {
    const el = scrollRef.current;
    if (!el || !scrollableRef.current) return;
    e.preventDefault();
    e.stopPropagation();
    draggingRef.current = { startY: e.clientY, startScrollTop: el.scrollTop };
    clearHideTimer();
    trackRef.current?.classList.add("visible", "dragging");
  };

  return (
    <div
      ref={trackRef}
      className="overlay-scrollbar"
      style={{ top: `${topOffset}px` }}
      onMouseDown={handleTrackMouseDown}
      onMouseEnter={() => {
        hoveringEdgeRef.current = true;
        clearHideTimer();
        setVisible(true);
      }}
      onMouseLeave={() => {
        hoveringEdgeRef.current = false;
        if (!draggingRef.current) scheduleHide();
      }}
      aria-hidden="true"
    >
      <div
        ref={thumbRef}
        className="overlay-scrollbar-thumb"
        onMouseDown={handleThumbMouseDown}
      />
    </div>
  );
}
