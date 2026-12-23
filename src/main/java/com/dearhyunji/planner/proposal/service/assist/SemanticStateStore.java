package com.dearhyunji.planner.proposal.service.assist;

import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;

import com.dearhyunji.planner.proposal.domain.ProposalSemanticState;
import com.dearhyunji.planner.proposal.repository.ProposalSemanticStateRepository;

/** LLM을 기다리지 않는 짧은 트랜잭션으로 마지막 성공 결과와 미해결 충돌을 보존한다. */
@Component
public class SemanticStateStore {
    private final ProposalSemanticStateRepository repository;
    private final ObjectMapper mapper;
    private final TransactionTemplate writeTransaction;

    public SemanticStateStore(ProposalSemanticStateRepository repository, ObjectMapper mapper,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.mapper = mapper;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.writeTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Optional<Snapshot> latest(long plannerId, long requestId) {
        return repository.findByPlannerIdAndTripRequestId(plannerId, requestId)
                .map(state -> new Snapshot(state.getInputHash(),
                        mapper.readValue(state.getResultJson(), SemanticCheck.class), state.getCheckedAt()));
    }

    public void remember(long plannerId, long requestId, String inputHash, SemanticCheck checked, Instant now) {
        String json = mapper.writeValueAsString(checked);
        try {
            save(plannerId, requestId, inputHash, json, now);
        } catch (DataIntegrityViolationException concurrentInsert) {
            // 같은 플래너·의뢰서의 첫 검증이 동시에 끝났으면 생성된 행을 잠그고 갱신한다.
            save(plannerId, requestId, inputHash, json, now);
        }
    }

    private void save(long plannerId, long requestId, String inputHash, String json, Instant now) {
        writeTransaction.executeWithoutResult(status -> {
            // 없는 행에 FOR UPDATE를 걸면 InnoDB의 gap lock끼리 첫 INSERT가 교착될 수 있다.
            ProposalSemanticState state = repository.findByPlannerIdAndTripRequestId(plannerId, requestId).isEmpty()
                    ? ProposalSemanticState.of(plannerId, requestId)
                    : repository.findForUpdate(plannerId, requestId).orElseThrow();
            state.checked(inputHash, json, now);
            repository.saveAndFlush(state);
        });
    }

    public record Snapshot(String inputHash, SemanticCheck result, Instant checkedAt) {
    }
}
