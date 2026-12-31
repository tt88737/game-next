package com.gamenext.member.service;

import com.gamenext.common.api.MakeupCardApi;
import com.gamenext.member.mapper.MemberUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class MemberMakeupCardService implements MakeupCardApi {

    private final MemberUserMapper memberUserMapper;

    @Override
    public int getCardBalance(Long userId) {
        if (userId == null) {
            return 0;
        }
        Integer val = memberUserMapper.selectMakeupCards(userId);
        return val == null ? 0 : Math.max(val, 0);
    }

    @Override
    public int incrementCards(Long userId, int delta) {
        if (userId == null || delta <= 0) {
            return getCardBalance(userId);
        }
        memberUserMapper.incrementMakeupCards(userId, delta, LocalDateTime.now(ZoneOffset.UTC));
        return getCardBalance(userId);
    }

    @Override
    public Integer deductOneCardIfSufficient(Long userId) {
        if (userId == null) {
            return null;
        }
        int updated = memberUserMapper.deductMakeupCardIfSufficient(userId, LocalDateTime.now(ZoneOffset.UTC));
        if (updated != 1) {
            return null;
        }
        return getCardBalance(userId);
    }
}
