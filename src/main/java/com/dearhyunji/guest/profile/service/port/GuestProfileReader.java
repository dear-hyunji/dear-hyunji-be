package com.dearhyunji.guest.profile.service.port;

import java.util.Optional;

public interface GuestProfileReader {

    Optional<GuestProfileSnapshot> findByAccountId(long accountId);
}
