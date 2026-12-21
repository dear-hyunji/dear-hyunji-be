package com.dearhyunji.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;

@Component
public class GuestFixture {

    private final AccountLinkService accountLinkService;
    private final GuestSetupService guestSetupService;
    private final JdbcTemplate jdbcTemplate;

    public GuestFixture(AccountLinkService accountLinkService, GuestSetupService guestSetupService,
            JdbcTemplate jdbcTemplate) {
        this.accountLinkService = accountLinkService;
        this.guestSetupService = guestSetupService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public long travelZoneId() {
        return jdbcTemplate.queryForObject(
                "select min(id) from regions where type = 'TRAVEL_ZONE' and active = true", Long.class);
    }

    public long regionGroupId() {
        return jdbcTemplate.queryForObject(
                "select min(id) from regions where type = 'REGION_GROUP'", Long.class);
    }

    public long guestProfile(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        return guestSetupService.setUp(accountId,
                new SetupRequest("유빈" + Math.abs(providerId.hashCode() % 1000), String.valueOf(travelZoneId()), true, true, true, false));
    }
}
