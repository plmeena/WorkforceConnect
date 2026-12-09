"use client";

import { useMemo, useState } from "react";

export type PlannerShift = {
  id: string;
  title: string;
  startsAt: string;
  endsAt: string;
  timezone?: string;
  status?: string;
  location?: string;
  employer?: string;
  headcount?: number;
  confirmedCount?: number;
  pendingOfferCount?: number;
  hourlyPayAmount?: number | string | null;
  currencyCode?: string | null;
  description?: string;
  offerId?: string;
};

type Props = {
  role: "employer" | "worker";
  shifts: PlannerShift[];
  selectedId?: string;
  busy?: boolean;
  onSelectShift?: (shift: PlannerShift) => void;
  onFindWorkers?: (shift: PlannerShift) => void;
  onRespondOffer?: (offerId: string, accept: boolean) => void;
};

const DAY_LABELS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];

function dateKey(date: Date, timezone: string) {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: timezone, year: "numeric", month: "2-digit", day: "2-digit"
  }).formatToParts(date);
  const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}

function shiftTime(shift: PlannerShift) {
  const timezone = shift.timezone || "UTC";
  try {
    const date = new Intl.DateTimeFormat(undefined, {
      timeZone: timezone, weekday: "short", month: "short", day: "numeric"
    }).format(new Date(shift.startsAt));
    const start = new Intl.DateTimeFormat(undefined, {
      timeZone: timezone, hour: "numeric", minute: "2-digit"
    }).format(new Date(shift.startsAt));
    const end = new Intl.DateTimeFormat(undefined, {
      timeZone: timezone, hour: "numeric", minute: "2-digit"
    }).format(new Date(shift.endsAt));
    return `${date} · ${start}–${end}`;
  } catch { return `${shift.startsAt} – ${shift.endsAt}`; }
}

function hours(shift: PlannerShift) {
  const value = (new Date(shift.endsAt).getTime() - new Date(shift.startsAt).getTime()) / 3600000;
  return Number.isFinite(value) && value > 0 ? value : 0;
}

export default function ShiftPlanner({
  role, shifts, selectedId, busy = false, onSelectShift, onFindWorkers, onRespondOffer
}: Props) {
  const [month, setMonth] = useState(() => new Date(new Date().getFullYear(), new Date().getMonth(), 1));
  const [view, setView] = useState<"month" | "week">("month");
  const [weekAnchor, setWeekAnchor] = useState(() => new Date());
  const [activeId, setActiveId] = useState<string | undefined>(selectedId);

  const active = shifts.find(shift => shift.id === (selectedId || activeId)) ?? shifts.find(shift => shift.id === activeId);
  const now = Date.now();
  const upcoming = shifts.filter(shift => new Date(shift.startsAt).getTime() >= now);
  const pending = shifts.filter(shift => shift.status === "OFFERED");
  const confirmed = shifts.filter(shift => ["CONFIRMED", "COMPLETED"].includes(shift.status || ""));
  const open = shifts.filter(shift => shift.status === "OPEN");
  const openSlots = shifts.reduce((total, shift) => total + Math.max(0, (shift.headcount || 0) - (shift.confirmedCount || 0)), 0);
  const upcomingHours = upcoming.filter(shift => ["CONFIRMED", "COMPLETED"].includes(shift.status || ""))
    .reduce((total, shift) => total + hours(shift), 0);

  const visibleDays = useMemo(() => {
    if (view === "month") {
      const first = new Date(month.getFullYear(), month.getMonth(), 1);
      const offset = first.getDay();
      const count = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
      return Array.from({ length: Math.ceil((offset + count) / 7) * 7 }, (_, index) => {
        const day = index - offset + 1;
        return day > 0 && day <= count ? new Date(month.getFullYear(), month.getMonth(), day) : null;
      });
    }
    const start = new Date(weekAnchor);
    start.setHours(0, 0, 0, 0);
    start.setDate(start.getDate() - start.getDay());
    return Array.from({ length: 7 }, (_, index) => {
      const date = new Date(start);
      date.setDate(start.getDate() + index);
      return date;
    });
  }, [month, view, weekAnchor]);

  const shiftsByDate = useMemo(() => {
    const map = new Map<string, PlannerShift[]>();
    shifts.forEach(shift => {
      const key = dateKey(new Date(shift.startsAt), shift.timezone || "UTC");
      map.set(key, [...(map.get(key) || []), shift]);
    });
    return map;
  }, [shifts]);

  const monthTitle = month.toLocaleDateString(undefined, { month: "long", year: "numeric" });
  const weekTitle = visibleDays[0] && visibleDays[6]
    ? `${visibleDays[0].toLocaleDateString(undefined, { month: "short", day: "numeric" })} – ${visibleDays[6].toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" })}`
    : monthTitle;

  function moveCalendar(direction: number) {
    if (view === "month") setMonth(current => new Date(current.getFullYear(), current.getMonth() + direction, 1));
    else setWeekAnchor(current => {
      const next = new Date(current);
      next.setDate(next.getDate() + direction * 7);
      return next;
    });
  }

  function select(shift: PlannerShift) {
    setActiveId(shift.id);
    onSelectShift?.(shift);
  }

  return (
    <section className="shift-planner">
      <div className="planner-summary">
        {role === "employer" ? <>
          <Summary label="Total shifts" value={shifts.length} detail="Across this workspace" />
          <Summary label="Open shifts" value={open.length} detail="Accepting worker offers" />
          <Summary label="Open slots" value={openSlots} detail="Not yet confirmed" />
          <Summary label="Pending offers" value={shifts.reduce((sum, shift) => sum + (shift.pendingOfferCount || 0), 0)} detail="Awaiting responses" />
        </> : <>
          <Summary label="Upcoming shifts" value={upcoming.length} detail="Offers and scheduled work" />
          <Summary label="Pending offers" value={pending.length} detail="Your response needed" />
          <Summary label="Confirmed shifts" value={confirmed.length} detail="Added to your schedule" />
          <Summary label="Scheduled hours" value={upcomingHours.toFixed(1)} detail="Upcoming confirmed hours" />
        </>}
      </div>

      <article className="panel planner-calendar">
        <div className="planner-toolbar">
          <div>
            <p className="eyebrow">{role === "employer" ? "WORKFORCE COVERAGE" : "MY WORK SCHEDULE"}</p>
            <h3>{view === "month" ? monthTitle : weekTitle}</h3>
          </div>
          <div className="planner-controls">
            <div className="planner-view-switch" aria-label="Calendar view">
              <button type="button" className={view === "month" ? "selected" : ""} onClick={() => setView("month")}>Month</button>
              <button type="button" className={view === "week" ? "selected" : ""} onClick={() => setView("week")}>Week</button>
            </div>
            <button type="button" aria-label="Previous period" onClick={() => moveCalendar(-1)}>‹</button>
            <button type="button" aria-label="Next period" onClick={() => moveCalendar(1)}>›</button>
            <button type="button" className="planner-today" onClick={() => { const today = new Date(); setMonth(new Date(today.getFullYear(), today.getMonth(), 1)); setWeekAnchor(today); }}>Today</button>
          </div>
        </div>
        <div className={view === "month" ? "planner-grid planner-month" : "planner-grid planner-week"}>
          {DAY_LABELS.map(day => <div className="planner-weekday" key={day}>{day}</div>)}
          {visibleDays.map((day, index) => {
            if (!day) return <div className="planner-day planner-day-empty" key={`empty-${index}`} />;
            const key = `${day.getFullYear()}-${String(day.getMonth() + 1).padStart(2, "0")}-${String(day.getDate()).padStart(2, "0")}`;
            const events = shiftsByDate.get(key) || [];
            const isToday = dateKey(new Date(), "UTC") === key;
            return <div className={`planner-day ${isToday ? "planner-day-today" : ""}`} key={key}>
              <div className="planner-day-number">{day.getDate()}</div>
              <div className="planner-events">
                {events.slice(0, view === "month" ? 3 : 8).map(shift => (
                  <button type="button" key={shift.id} title={`${shift.title} · ${shiftTime(shift)}`}
                    className={`planner-event status-${(shift.status || "draft").toLowerCase()} ${(selectedId || activeId) === shift.id ? "is-selected" : ""}`}
                    onClick={() => select(shift)}>
                    <span>{shift.title}</span><small>{new Date(shift.startsAt).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })}</small>
                  </button>
                ))}
                {events.length > (view === "month" ? 3 : 8) && <span className="planner-more">+{events.length - (view === "month" ? 3 : 8)} more</span>}
              </div>
            </div>;
          })}
        </div>
        <div className="planner-legend">
          {role === "employer" ? <><span><i className="legend-dot open" />Open</span><span><i className="legend-dot filled" />Filled</span><span><i className="legend-dot draft" />Draft</span></>
            : <><span><i className="legend-dot offered" />Offer</span><span><i className="legend-dot confirmed" />Confirmed</span><span><i className="legend-dot completed" />Completed</span></>}
        </div>
      </article>

      <article className="panel planner-detail">
        <div className="planner-detail-heading">
          <div><p className="eyebrow">SHIFT DETAILS</p><h3>{active ? active.title : "Select a shift"}</h3></div>
          {active && <span className={`planner-status status-${(active.status || "draft").toLowerCase()}`}>{active.status || "Scheduled"}</span>}
        </div>
        {!active ? <p className="hint">Select a shift in the calendar to see its schedule, location and next actions.</p> : <>
          <p className="planner-detail-time">{shiftTime(active)} <span>· {active.timezone || "UTC"}</span></p>
          <div className="planner-detail-facts">
            <div><span>Location</span><strong>{active.location || "Location not provided"}</strong></div>
            <div><span>{role === "employer" ? "Coverage" : "Employer"}</span><strong>{role === "employer" ? `${active.confirmedCount || 0} / ${active.headcount || 0} confirmed` : (active.employer || "Employer")}</strong></div>
            <div><span>Pay</span><strong>{active.hourlyPayAmount == null ? "Not specified" : `${active.currencyCode || "USD"} ${active.hourlyPayAmount}/hr`}</strong></div>
            <div><span>Duration</span><strong>{hours(active).toFixed(1)} hours</strong></div>
          </div>
          {active.description && <p className="planner-description">{active.description}</p>}
          {role === "employer" && <div className="planner-actions">
            {active.status === "OPEN" && <button type="button" className="button" disabled={busy} onClick={() => onFindWorkers?.(active)}>Find eligible workers & assign</button>}
            {active.status === "DRAFT" && <span className="hint">Publish this draft to open it for eligible-worker matching.</span>}
            {active.status === "FILLED" && <span className="planner-confirmed-note">This shift is fully staffed.</span>}
          </div>}
          {role === "worker" && active.status === "OFFERED" && active.offerId && <div className="planner-actions">
            <button type="button" className="button" disabled={busy} onClick={() => onRespondOffer?.(active.offerId!, true)}>Accept offer</button>
            <button type="button" className="button button-secondary" disabled={busy} onClick={() => onRespondOffer?.(active.offerId!, false)}>Decline</button>
          </div>}
        </>}
      </article>
    </section>
  );
}

function Summary({ label, value, detail }: { label: string; value: string | number; detail: string }) {
  return <div className="planner-summary-card"><span>{label}</span><strong>{value}</strong><small>{detail}</small></div>;
}
