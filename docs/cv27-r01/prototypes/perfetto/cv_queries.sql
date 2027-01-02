-- CineVault trace questions. Run: trace_processor_shell query -f cv_queries.sql <trace>
-- The process is found by its name, or by its main thread when names were not recorded.
CREATE PERFETTO VIEW cv_proc AS
SELECT DISTINCT p.upid, p.pid FROM process p LEFT JOIN thread t USING (upid)
WHERE p.name GLOB 'com.sole.cinevault*' OR (t.tid = p.pid AND t.name GLOB '*cinevault*');

CREATE PERFETTO VIEW cv_slice AS
SELECT s.id, s.ts, s.dur, s.name, t.name AS thread, t.tid = p.pid AS is_main
FROM slice s JOIN thread_track k ON s.track_id = k.id JOIN thread t USING (utid) JOIN cv_proc p USING (upid)
WHERE s.dur > 0;

CREATE PERFETTO VIEW cv_span AS SELECT (trace_end() - trace_start()) / 60e9 AS minutes;

-- Q1 UI work per frame on the main thread.
SELECT 'Q1 doFrame' AS q, count(*) AS frames, round(count(*) / (SELECT minutes FROM cv_span), 1) AS per_min,
  round(percentile(dur, 50) / 1e6, 2) AS p50_ms, round(percentile(dur, 95) / 1e6, 2) AS p95_ms,
  sum(dur > 16666667) AS over_16_7ms, round(max(dur) / 1e6, 1) AS worst_ms
FROM cv_slice WHERE is_main AND name GLOB 'Choreographer#doFrame*';

-- Q2 the app's own sections, once they exist (names start with cv.).
SELECT 'Q2 cv sections' AS q, name, is_main, count(*) AS n, round(count(*) / (SELECT minutes FROM cv_span), 1) AS per_min,
  round(sum(dur) / 1e6, 1) AS total_ms, round(max(dur) / 1e6, 2) AS worst_ms
FROM cv_slice WHERE name GLOB 'cv.*' GROUP BY name, is_main ORDER BY total_ms DESC;

-- Q3 processor time by thread: what runs besides the film.
SELECT 'Q3 cpu by thread' AS q, t.name AS thread, round(sum(s.dur) / 1e6, 1) AS cpu_ms,
  round(100.0 * sum(s.dur) / (trace_end() - trace_start()), 2) AS pct_of_one_core
FROM sched s JOIN thread t USING (utid) JOIN cv_proc USING (upid)
WHERE s.dur > 0 GROUP BY t.utid ORDER BY cpu_ms DESC LIMIT 15;

-- Q4 main thread waiting for storage (state D).
SELECT 'Q4 main blocked' AS q, count(*) AS n, round(sum(ts.dur) / 1e6, 1) AS total_ms, round(max(ts.dur) / 1e6, 2) AS worst_ms
FROM thread_state ts JOIN thread t USING (utid) JOIN cv_proc p USING (upid)
WHERE t.tid = p.pid AND ts.state IN ('D', 'DK') AND ts.dur > 0;

-- Q5 memory growth per hour, straight line through all samples.
SELECT 'Q5 memory' AS q, k.name, count(*) AS samples, round(max(c.value) / 1048576, 1) AS max_mb,
  round((count(*) * sum(h * c.value) - sum(h) * sum(c.value)) / nullif(count(*) * sum(h * h) - sum(h) * sum(h), 0) / 1048576, 1) AS mb_per_hour
FROM (SELECT *, (ts - trace_start()) / 3600e9 AS h FROM counter) c
JOIN process_counter_track k ON c.track_id = k.id JOIN cv_proc USING (upid)
WHERE k.name GLOB 'mem.rss*' GROUP BY k.name;

-- Q6 battery charge used per hour (microamp hours to milliamp hours). Unplugged only.
SELECT 'Q6 battery' AS q, round((max(CASE WHEN r = 1 THEN value END) - max(CASE WHEN l = 1 THEN value END)) / 1000
  / nullif((max(ts) - min(ts)) / 3600e9, 0), 1) AS mah_per_hour
FROM (SELECT c.ts, c.value, row_number() OVER (ORDER BY c.ts) AS r, row_number() OVER (ORDER BY c.ts DESC) AS l
  FROM counter c JOIN track k ON c.track_id = k.id WHERE k.name = 'batt.charge_uah');

-- Q7 average GPU clock, weighted by time.
SELECT 'Q7 gpu clock' AS q, round(sum(value * d) / nullif(sum(d), 0)) AS avg_freq, max(value) AS max_freq
FROM (SELECT c.value, lead(c.ts, 1, trace_end()) OVER (PARTITION BY c.track_id ORDER BY c.ts) - c.ts AS d
  FROM counter c JOIN gpu_counter_track k ON c.track_id = k.id WHERE k.name = 'gpufreq');

-- Q8 the app's own counters (cv.trace.bytesWritten, cv.gpu.picture_us and so on).
SELECT 'Q8 cv counters' AS q, k.name, count(*) AS n, min(c.value) AS lowest, max(c.value) AS highest,
  round((max(c.value) - min(c.value)) / (SELECT minutes FROM cv_span), 0) AS change_per_min
FROM counter c JOIN process_counter_track k ON c.track_id = k.id JOIN cv_proc USING (upid)
WHERE k.name GLOB 'cv.*' GROUP BY k.name;

-- Q9 frames Android counted as late, and why (Android 12 or newer).
SELECT 'Q9 late frames' AS q, a.jank_type, count(*) AS n, round(max(a.dur) / 1e6, 1) AS worst_ms
FROM actual_frame_timeline_slice a JOIN cv_proc USING (upid) GROUP BY a.jank_type ORDER BY n DESC;
