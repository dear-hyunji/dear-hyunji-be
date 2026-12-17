package com.dearhyunji.guest.review.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.review.domain.Review;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByGuestProfileIdAndProposalId(Long guestProfileId, Long proposalId);

    boolean existsByGuestProfileIdAndPlannerIdAndScoreMonth(Long guestProfileId, Long plannerId,
            LocalDate scoreMonth);

    @Query("""
            select r.plannerId, count(r), coalesce(sum(r.score), 0) from Review r
            where r.plannerId in :plannerIds and r.scoreMonth is not null
            group by r.plannerId
            """)
    List<Object[]> sumCountedScores(@Param("plannerIds") Collection<Long> plannerIds);

    @Query("""
            select new com.dearhyunji.guest.review.repository.ReviewQuoteRow(
                r.text, g.nickname, t.women, t.men, t.startDate)
            from Review r
            join GuestProfile g on g.id = r.guestProfileId
            join TripRequest t on t.id = r.tripRequestId
            where r.plannerId = :plannerId and r.text <> ''
            order by r.createdAt desc, r.id desc
            """)
    List<ReviewQuoteRow> findLatestQuotes(@Param("plannerId") Long plannerId, Pageable pageable);

    @Query("select r.proposalId from Review r where r.guestProfileId = :guestProfileId")
    List<Long> findReviewedProposalIds(@Param("guestProfileId") Long guestProfileId);
}
