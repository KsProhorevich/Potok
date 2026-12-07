import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ComposedChart,
  Legend,
  Line,
  ReferenceArea,
  ReferenceLine,
  ResponsiveContainer,
  Scatter,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { formatNumber } from "../utils/format";

const GRID = "var(--grid)";
const AXIS = "var(--muted)";
const LINE = "var(--accent)";
const ANOMALY = "var(--critical)";
const RANGE = "var(--accent)";
const TARGET = "var(--warning)";
const COMPARE = ["var(--accent)", "var(--ok)", "var(--warning)", "var(--series-4)"];
const tick = { fill: AXIS, fontSize: 11, fontFamily: "Manrope, Segoe UI, sans-serif" };
const tooltipProps = {
  contentStyle: {
    background: "var(--bg-elev)",
    border: "1px solid var(--line)",
    borderRadius: 12,
    color: "var(--text)",
    boxShadow: "0 12px 32px rgba(0,0,0,0.35)",
  },
  labelStyle: { color: "var(--text)", marginBottom: 4 },
  itemStyle: { color: "var(--text)" },
  cursor: { stroke: "var(--line)" },
};

function tip(value, name) {
  return [formatNumber(value), name];
}

function axisProps(extra) {
  return {
    stroke: AXIS,
    tick,
    tickLine: false,
    axisLine: { stroke: GRID },
    ...extra,
  };
}

export function TimeSeriesChart({ data, unit, expectedMin, expectedMax, target }) {
  if (!data?.length) return <div className="empty">Нет точек для графика за выбранный период</div>;
  return (
    <div className="chart-box" data-testid="time-series">
      <ResponsiveContainer width="100%" height="100%">
        <ComposedChart data={data} margin={{ top: 12, right: 12, left: 0, bottom: 4 }}>
          <CartesianGrid stroke={GRID} vertical={false} strokeDasharray="4 8" />
          <XAxis dataKey="timeLabel" minTickGap={28} {...axisProps()} />
          <YAxis width={72} tickFormatter={(value) => `${formatNumber(value, 1)}${unit ? ` ${unit}` : ""}`} {...axisProps()} />
          <Tooltip formatter={tip} {...tooltipProps} />
          <Legend wrapperStyle={{ fontSize: 12, paddingTop: 8 }} />
          {expectedMin !== null && expectedMin !== undefined && expectedMax !== null && expectedMax !== undefined && (
            <ReferenceArea y1={Number(expectedMin)} y2={Number(expectedMax)} fill={RANGE} fillOpacity={0.12} />
          )}
          {target !== null && target !== undefined && (
            <ReferenceLine y={Number(target)} stroke={TARGET} strokeDasharray="4 4" label={{ value: "Цель", fill: TARGET, fontSize: 11, position: "insideTopRight" }} />
          )}
          <Line type="monotone" dataKey="value" name="Фактическое значение" stroke={LINE} dot={false} strokeWidth={2.2} isAnimationActive={false} />
          <Scatter dataKey="anomaly" name="Отклонение" fill={ANOMALY} isAnimationActive={false} />
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  );
}

export function SeverityChart({ data }) {
  if (!data?.some((item) => item.count > 0)) return <div className="empty">Отклонений за период нет</div>;
  return (
    <div className="chart-box" data-testid="severity-chart">
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} margin={{ top: 12, right: 12, left: 0, bottom: 4 }} barSize={42}>
          <CartesianGrid stroke={GRID} vertical={false} strokeDasharray="4 8" />
          <XAxis dataKey="name" {...axisProps()} />
          <YAxis allowDecimals={false} width={40} {...axisProps()} />
          <Tooltip {...tooltipProps} />
          <Bar dataKey="count" name="Количество" radius={[6, 6, 0, 0]} isAnimationActive={false}>
            {data.map((item) => (
              <Cell key={item.name} fill={String(item.name).includes("Крит") ? ANOMALY : TARGET} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export function TimelineChart({ data }) {
  if (!data?.length) return <div className="empty">Нет отклонений на временной шкале</div>;
  return (
    <div className="chart-box">
      <ResponsiveContainer width="100%" height="100%">
        <ComposedChart data={data} margin={{ top: 12, right: 12, left: 0, bottom: 4 }}>
          <CartesianGrid stroke={GRID} vertical={false} strokeDasharray="4 8" />
          <XAxis dataKey="timeLabel" minTickGap={28} {...axisProps()} />
          <YAxis allowDecimals={false} width={40} {...axisProps()} />
          <Tooltip {...tooltipProps} />
          <Legend wrapperStyle={{ fontSize: 12, paddingTop: 8 }} />
          <Line type="monotone" dataKey="value" name="Отклонения за час" stroke={ANOMALY} dot={false} strokeWidth={2.2} isAnimationActive={false} />
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  );
}

export function CompareChart({ series }) {
  if (!series?.length || series.every((item) => !item.points?.length)) {
    return <div className="empty">Нет данных для сравнения</div>;
  }
  const map = new Map();
  series.forEach((item) => {
    item.points.forEach((point) => {
      const row = map.get(point.timestamp) || { timestamp: point.timestamp, timeLabel: point.timeLabel };
      row[item.code] = Number(point.value);
      map.set(point.timestamp, row);
    });
  });
  const data = Array.from(map.values());
  return (
    <div className="chart-box">
      <ResponsiveContainer width="100%" height="100%">
        <ComposedChart data={data} margin={{ top: 12, right: 12, left: 0, bottom: 4 }}>
          <CartesianGrid stroke={GRID} vertical={false} strokeDasharray="4 8" />
          <XAxis dataKey="timeLabel" minTickGap={28} {...axisProps()} />
          <YAxis width={64} tickFormatter={(value) => formatNumber(value, 1)} {...axisProps()} />
          <Tooltip formatter={tip} {...tooltipProps} />
          <Legend wrapperStyle={{ fontSize: 12, paddingTop: 8 }} />
          {series.map((item, index) => (
            <Line key={item.code} type="monotone" dataKey={item.code} name={item.name} stroke={COMPARE[index % COMPARE.length]} dot={false} strokeWidth={2} isAnimationActive={false} />
          ))}
        </ComposedChart>
      </ResponsiveContainer>
    </div>
  );
}
