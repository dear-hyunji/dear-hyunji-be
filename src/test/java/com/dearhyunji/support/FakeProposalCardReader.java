package com.dearhyunji.support;

import java.util.HashMap;
import java.util.Collection;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalCardReader;

@Component
public class FakeProposalCardReader implements ProposalCardReader {

    private final JdbcTemplate jdbcTemplate;

    public FakeProposalCardReader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Map<Long, ProposalCard> getProposalCards(Collection<Long> proposalIds) {
        Map<Long, ProposalCard> cards = new HashMap<>();
        for (Long id : proposalIds) {
            jdbcTemplate.query("select region_id, (select count(*) from proposal_slots s where s.proposal_id = p.id) "
                            + "from proposals p where p.id = ?",
                    rs -> {
                        cards.put(id, new ProposalCard(rs.getLong(1), rs.getInt(2)));
                    }, id);
        }
        return cards;
    }
}
