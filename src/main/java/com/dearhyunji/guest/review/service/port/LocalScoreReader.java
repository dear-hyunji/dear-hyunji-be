package com.dearhyunji.guest.review.service.port;

import java.util.List;
import java.util.Map;

public interface LocalScoreReader {

    Map<Long, LocalScore> getLocalScores(List<Long> plannerIds);
}
