import { useState } from 'react';
import { Alert, Button, Empty, Segmented, Space, Spin, Table, Typography } from 'antd';
import { CalendarOutlined, UnorderedListOutlined } from '@ant-design/icons';
import type { DayRecord } from '../../api/attendance';
import { errorMessage } from '../../api/client';
import AttendanceCalendar from '../../components/AttendanceCalendar';
import { StatusTag } from '../../components/common';
import { useStudentAttendanceThisYear } from '../../hooks/useStudentAttendance';
import { formatDate, formatPercent } from '../../utils/format';

const { Text } = Typography;

/** Attendance of one student this year, with calendar and list views (F20). */
export default function StudentAttendanceTab({ studentId }: { studentId: number }) {
  const query = useStudentAttendanceThisYear(studentId);
  const [view, setView] = useState<'calendar' | 'list'>('calendar');

  if (query.isLoading) {
    return (
      <div style={{ display: 'flex', justifyContent: 'center', padding: 32 }}>
        <Spin />
      </div>
    );
  }
  if (query.isError) {
    return (
      <Alert
        type="error"
        showIcon
        message={errorMessage(query.error)}
        action={
          <Button size="small" onClick={() => query.refetch()}>
            Retry
          </Button>
        }
      />
    );
  }
  const summary = query.data;
  if (!summary) return null;

  return (
    <Space direction="vertical" size={12} style={{ width: '100%' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
        <Text type={summary.low ? 'danger' : 'secondary'}>
          {formatPercent(summary.percentage)} · Present {summary.present} · Late {summary.late} · Absent{' '}
          {summary.absent} · Excused {summary.excused}
        </Text>
        <Segmented
          size="small"
          value={view}
          onChange={(v) => setView(v as 'calendar' | 'list')}
          options={[
            { label: 'Calendar', value: 'calendar', icon: <CalendarOutlined /> },
            { label: 'List', value: 'list', icon: <UnorderedListOutlined /> },
          ]}
        />
      </div>

      {view === 'calendar' ? (
        <AttendanceCalendar records={summary.records} />
      ) : (
        <Table<DayRecord>
          rowKey="date"
          size="small"
          dataSource={summary.records}
          pagination={{ pageSize: 20, hideOnSinglePage: true }}
          scroll={{ x: 'max-content' }}
          columns={[
            { title: 'Date', dataIndex: 'date', render: (value: string) => formatDate(value) },
            { title: 'Status', dataIndex: 'status', render: (value: string) => <StatusTag value={value} /> },
            { title: 'Remarks', dataIndex: 'remarks', render: (value?: string | null) => value || '-' },
          ]}
          locale={{ emptyText: <Empty description="No attendance recorded yet" /> }}
        />
      )}
    </Space>
  );
}
