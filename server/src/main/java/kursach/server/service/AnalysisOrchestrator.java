package kursach.server.service;

import kursach.server.domain.AnalysisJob;
import kursach.server.domain.Codes;
import kursach.server.repository.AnalysisJobRepository;
import kursach.server.repository.ProcessMetricRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AnalysisOrchestrator {
    private final AnalysisJobRepository jobs;
    private final ProcessMetricRepository metrics;
    private final AnalysisWorker worker;

    public AnalysisOrchestrator(AnalysisJobRepository jobs, ProcessMetricRepository metrics, AnalysisWorker worker) {
        this.jobs = jobs;
        this.metrics = metrics;
        this.worker = worker;
    }

    @Transactional
    public UUID schedule(UUID metricId, String trigger, UUID userId) {
        if (!metrics.existsById(metricId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Показатель не найден");
        }
        if (!"MANUAL".equals(trigger) && busy(metricId)) {
            if (!"FOLLOW_UP".equals(trigger)) {
                armFollowUp(metricId);
            }
            return null;
        }
        AnalysisJob job = new AnalysisJob();
        job.setMetric(metrics.getReferenceById(metricId));
        job.setStatus(Codes.JobStatus.PENDING);
        job.setTriggerType(trigger);
        job.setRequestedBy(userId);
        jobs.saveAndFlush(job);
        UUID jobId = job.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    worker.runAsync(jobId);
                }
            });
        } else {
            worker.runAsync(jobId);
        }
        return jobId;
    }

    private boolean busy(UUID metricId) {
        return jobs.existsByMetric_IdAndStatusInAndCreatedAtAfter(
                metricId,
                List.of(Codes.JobStatus.PENDING, Codes.JobStatus.RUNNING),
                Instant.now().minusSeconds(8)
        );
    }

    private void armFollowUp(UUID metricId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                worker.followUp(metricId);
            }
        });
    }
}
