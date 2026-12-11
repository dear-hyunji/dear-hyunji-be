package com.dearhyunji.guest.review.service;

import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.llm.ContactMasker;
import com.dearhyunji.guest.review.repository.ReviewQuoteRow;
import com.dearhyunji.guest.review.repository.ReviewRepository;
import com.dearhyunji.guest.review.service.port.LatestReviewReader;
import com.dearhyunji.guest.review.service.port.ReviewQuote;

@Component
public class LatestReviewAdapter implements LatestReviewReader {

    private final ReviewRepository reviewRepository;

    public LatestReviewAdapter(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReviewQuote> findLatestReview(long plannerId) {
        return reviewRepository.findLatestQuotes(plannerId, PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(LatestReviewAdapter::quote);
    }

    private static ReviewQuote quote(ReviewQuoteRow row) {
        String meta = row.nickname() + " · " + (row.women() + row.men()) + "인 · "
                + row.startDate().getMonthValue() + "월 여행";
        return new ReviewQuote(ContactMasker.mask(row.text()), meta);
    }
}
