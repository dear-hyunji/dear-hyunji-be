package com.dearhyunji.guest.triprequest.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.triprequest.domain.TripRequest;

public interface TripRequestRepository extends JpaRepository<TripRequest, Long> {
}
