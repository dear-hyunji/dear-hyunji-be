package com.dearhyunji.guest.review.service.port;

import java.util.Optional;

public interface LatestReviewReader {

    Optional<ReviewQuote> findLatestReview(long plannerId);
}
