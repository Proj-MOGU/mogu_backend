package com.mogu.member.application;

import com.mogu.common.auth.MemberId;
import java.net.URI;

public record PublicProfileResult(MemberId memberId, String nickname, String bio, URI profileImageUrl) {
    @Override
    public String toString() {
        return "PublicProfileResult[memberId=" + memberId + ", nickname=" + nickname + ", bio=" + bio
                + ", profileImageUrl=***]";
    }
}
