package io.github.jin3402.jobradar.web;

import io.github.jin3402.jobradar.domain.ApplyChannel;
import io.github.jin3402.jobradar.domain.Decision;
import io.github.jin3402.jobradar.domain.PostingKind;
import io.github.jin3402.jobradar.domain.UserStatus;
import io.github.jin3402.jobradar.persistence.PostingEntity;

import java.time.LocalDate;
import java.util.List;

public record PostingDto(
        long id, String source, PostingKind kind, String url, String title, String company, String category,
        List<String> skills, List<String> locations, Integer minCareer, Integer maxCareer, boolean newcomer,
        LocalDate deadline, String budget, String duration, String summary,
        ApplyChannel applyChannel, String applyLabel,
        int score, Decision decision, List<String> matched, List<String> reasons,
        UserStatus status, LocalDate firstSeen, boolean isNew, boolean watched) {

    static PostingDto of(PostingEntity e, LocalDate today, boolean watched) {
        return new PostingDto(e.getId(), e.getSource(), e.getKind(), e.getUrl(), e.getTitle(), e.getCompany(),
                e.getCategory(), e.getSkills(), e.getLocations(), e.getMinCareer(), e.getMaxCareer(), e.isNewcomer(),
                e.getDeadline(), e.getBudget(), e.getDuration(), e.getSummary(),
                e.getApplyChannel(), e.getApplyChannel().label(), e.getScore(), e.getDecision(),
                e.getMatchedSkills(), e.getReasons(), e.getUserStatus(), e.getFirstSeen(),
                e.getFirstSeen().equals(today), watched);
    }
}
