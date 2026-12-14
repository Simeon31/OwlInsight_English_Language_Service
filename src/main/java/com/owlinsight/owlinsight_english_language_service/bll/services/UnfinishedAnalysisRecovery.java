package com.owlinsight.owlinsight_english_language_service.bll.services;

import com.owlinsight.owlinsight_english_language_service.bll.interfaces.AnalysisLeases;
import com.owlinsight.owlinsight_english_language_service.dal.interfaces.AnalysisStore;
import com.owlinsight.owlinsight_english_language_service.domain.enums.AnalysisStatus;
import com.owlinsight.owlinsight_english_language_service.domain.models.Analysis;
import com.owlinsight.owlinsight_english_language_service.domain.models.AuditEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Background work does not survive a crash or restart. Unfinished analyses that no running instance takes care
 * of any more (see {@link ActiveAnalyses}) are marked FAILED, so their users see an error and can re-run them
 * instead of waiting forever. Analyses of other instances are left alone, so several can run side by side,
 * for example while a new version replaces the old one.
 */
@Component
public class UnfinishedAnalysisRecovery {
    private static final Logger log = LoggerFactory.getLogger(UnfinishedAnalysisRecovery.class);

    private final AnalysisStore analyses;
    private final AnalysisLeases leases;
    private final Clock clock;
    private Set<UUID> suspects = Set.of();

    public UnfinishedAnalysisRecovery(AnalysisStore analyses, AnalysisLeases leases, Clock clock) {
        this.analyses = analyses;
        this.leases = leases;
        this.clock = clock;
    }

    /**
     * Fails analyses only when they had no lease in the previous check either: a new analysis is stored a
     * moment before it gets its lease.
     */
    @Scheduled(fixedDelay = 30_000)
    public synchronized void failAbandonedAnalyses() {
        List<Analysis> unfinished = analyses.findUnfinished();
        Set<UUID> live = unfinished.isEmpty() ? Set.of()
                : leases.findLive(unfinished.stream().map(Analysis::getAnalysisId).toList(), clock.instant());
        Set<UUID> withoutLease = new HashSet<>();
        for (Analysis analysis : unfinished) {
            UUID id = analysis.getAnalysisId();
            if (live.contains(id)) {
                continue;
            }
            if (suspects.contains(id)) {
                fail(analysis);
            } else {
                withoutLease.add(id);
            }
        }
        suspects = withoutLease;
    }

    private void fail(Analysis analysis) {
        AnalysisStatus previous = analysis.getStatus();
        analysis.fail("The analysis was interrupted by a service restart. Please re-run the analysis.", clock.instant());
        if (analyses.updateStatus(analysis, previous, List.of(), AuditEvent.failed(analysis, previous))) {
            log.warn("Marked abandoned analysis {} as failed", analysis.getAnalysisId());
        }
    }
}
