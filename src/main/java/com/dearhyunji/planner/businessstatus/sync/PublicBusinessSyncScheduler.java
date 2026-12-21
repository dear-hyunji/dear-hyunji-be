package com.dearhyunji.planner.businessstatus.sync;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 04:10 인허가데이터를 동기화한다. app.scheduling.enabled=false면 돌지 않는다.
 * 한 페이지에 약 40초 걸려 몇십 분이 걸릴 수 있으므로 스케줄러 스레드(매분 도는 구독 갱신·의뢰서 마감과 공유)를 잡지 않고
 * 전용 스레드로 넘긴다. 앞선 동기화가 아직 돌고 있으면 이번 차례는 건너뛴다.
 */
@Component
public class PublicBusinessSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(PublicBusinessSyncScheduler.class);

    private final PublicBusinessSyncService syncService;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "public-business-sync");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean running = new AtomicBoolean();

    public PublicBusinessSyncScheduler(PublicBusinessSyncService syncService) {
        this.syncService = syncService;
    }

    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    public void run() {
        if (!running.compareAndSet(false, true)) {
            log.warn("앞선 인허가데이터 동기화가 아직 돌고 있어 이번 차례를 건너뜀");
            return;
        }
        executor.execute(() -> {
            try {
                syncService.syncAll();
            } catch (RuntimeException unexpected) {
                log.error("인허가데이터 동기화 중 예외", unexpected);
            } finally {
                running.set(false);
            }
        });
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
