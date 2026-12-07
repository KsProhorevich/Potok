package kursach.server.service;

import kursach.server.bootstrap.DemoDataSeeder;
import kursach.server.domain.BusinessProcess;
import kursach.server.domain.Codes;
import kursach.server.domain.MetricBucket;
import kursach.server.domain.ProcessMetric;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeriesAggregatorTest {
    @Test
    void groupsMinuteBucketsIntoFiveMinuteAverage() {
        ProcessMetric metric = new ProcessMetric();
        metric.setAggregation(Codes.AggregationType.AVG);
        MetricBucket first = bucket(metric, Instant.parse("2026-01-01T00:00:00Z"), 10, 1);
        MetricBucket second = bucket(metric, Instant.parse("2026-01-01T00:01:00Z"), 30, 1);
        List<SeriesAggregator.Point> points = SeriesAggregator.aggregate(List.of(first, second), 300);
        assertEquals(1, points.size());
        assertEquals(0, new BigDecimal("20.000000").compareTo(points.get(0).value()));
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), points.get(0).timestamp());
    }

    @Test
    void sumsCountBuckets() {
        ProcessMetric metric = new ProcessMetric();
        metric.setAggregation(Codes.AggregationType.SUM);
        MetricBucket first = bucket(metric, Instant.parse("2026-01-01T00:00:00Z"), 2, 2);
        first.setSumValue(new BigDecimal("2"));
        MetricBucket second = bucket(metric, Instant.parse("2026-01-01T00:04:00Z"), 5, 5);
        second.setSumValue(new BigDecimal("5"));
        List<SeriesAggregator.Point> points = SeriesAggregator.aggregate(List.of(first, second), 300);
        assertEquals(1, points.size());
        assertEquals(0, new BigDecimal("7").compareTo(points.get(0).value()));
    }

    @Test
    void seededSpikeIsFarAboveNormalProcessingTime() {
        BigDecimal spike = DemoDataSeeder.value("order_processing_time", 202, 240, new Random(1));
        BigDecimal normal = DemoDataSeeder.value("order_processing_time", 10, 240, new Random(1));
        assertTrue(spike.doubleValue() > 150);
        assertTrue(normal.doubleValue() < 80);
    }

    @Test
    void timeWindowRejectsInvertedRange() {
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> Support.TimeWindow.resolve(Instant.parse("2026-01-02T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z")));
    }

    private static MetricBucket bucket(ProcessMetric metric, Instant start, int avg, int count) {
        MetricBucket bucket = new MetricBucket();
        bucket.setMetric(metric);
        BusinessProcess process = new BusinessProcess();
        process.setCode("order-processing");
        metric.setProcess(process);
        bucket.setBucketStart(start);
        bucket.setGranularitySeconds(60);
        bucket.setSampleCount(count);
        bucket.setAvgValue(BigDecimal.valueOf(avg));
        bucket.setSumValue(BigDecimal.valueOf(avg));
        bucket.setMinValue(BigDecimal.valueOf(avg));
        bucket.setMaxValue(BigDecimal.valueOf(avg));
        return bucket;
    }
}
