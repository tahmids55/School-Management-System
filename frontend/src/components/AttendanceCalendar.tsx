import { useMemo } from 'react';
import { Calendar, Space, Tag, Tooltip } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import type { AttendanceStatus, DayRecord } from '../api/attendance';
import { humanize } from '../utils/format';
import { schoolToday } from '../utils/schoolDate';

const STATUS_STYLE: Record<AttendanceStatus, { bg: string; border: string; text: string; tag: string }> = {
  PRESENT: { bg: '#f6ffed', border: '#b7eb8f', text: '#389e0d', tag: 'green' },
  LATE: { bg: '#fffbe6', border: '#ffe58f', text: '#d48806', tag: 'gold' },
  ABSENT: { bg: '#fff2f0', border: '#ffccc7', text: '#cf1322', tag: 'red' },
  EXCUSED: { bg: '#e6f4ff', border: '#91caff', text: '#0958d9', tag: 'blue' },
};

const LEGEND: AttendanceStatus[] = ['PRESENT', 'LATE', 'ABSENT', 'EXCUSED'];

/** Month-view calendar coloring each recorded date by its attendance status. */
export default function AttendanceCalendar({ records }: { records: DayRecord[] }) {
  const byDate = useMemo(() => {
    const map = new Map<string, DayRecord>();
    for (const rec of records) {
      map.set(rec.date, rec);
    }
    return map;
  }, [records]);

  const fullCellRender = (date: Dayjs, info: { type: string; originNode: React.ReactNode }) => {
    if (info.type !== 'date') {
      return info.originNode;
    }
    const key = date.format('YYYY-MM-DD');
    const record = byDate.get(key);
    const palette = record ? STATUS_STYLE[record.status] : undefined;

    const cell = (
      <div
        className="ant-picker-cell-inner ant-picker-calendar-date"
        style={
          palette
            ? {
                background: palette.bg,
                border: `1px solid ${palette.border}`,
                color: palette.text,
                borderRadius: 6,
                fontWeight: 600,
              }
            : undefined
        }
      >
        <div className="ant-picker-calendar-date-value">{date.date()}</div>
      </div>
    );

    if (!record) return cell;
    const tip = record.remarks ? `${humanize(record.status)} — ${record.remarks}` : humanize(record.status);
    return <Tooltip title={tip}>{cell}</Tooltip>;
  };

  return (
    <Space direction="vertical" size={12} style={{ width: '100%' }}>
      <Space wrap size={6}>
        {LEGEND.map((status) => (
          <Tag key={status} color={STATUS_STYLE[status].tag}>
            {humanize(status)}
          </Tag>
        ))}
      </Space>
      <Calendar fullscreen={false} defaultValue={dayjs(schoolToday())} fullCellRender={fullCellRender} />
    </Space>
  );
}
