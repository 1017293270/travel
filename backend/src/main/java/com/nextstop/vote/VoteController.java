package com.nextstop.vote;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.nextstop.auth.SessionService;
import com.nextstop.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms/{code}")
public class VoteController {
    private final VoteService votes;
    private final SessionService sessions;

    public VoteController(VoteService votes, SessionService sessions) {
        this.votes = votes;
        this.sessions = sessions;
    }

    @GetMapping("/votes")
    ApiResponse<VoteService.VoteState> votes(@PathVariable String code, HttpServletRequest request) {
        return ApiResponse.of(votes.state(code, sessions.current(request)));
    }

    @PutMapping("/votes/{cityId}")
    ApiResponse<VoteService.VoteState> set(
            @PathVariable String code,
            @PathVariable UUID cityId,
            @Valid @RequestBody VoteRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(votes.set(code, cityId, input.value(), sessions.current(request)));
    }

    @DeleteMapping("/votes/{cityId}")
    ApiResponse<VoteService.VoteState> delete(
            @PathVariable String code,
            @PathVariable UUID cityId,
            HttpServletRequest request
    ) {
        return ApiResponse.of(votes.delete(code, cityId, sessions.current(request)));
    }

    @PostMapping("/vote-submission")
    ApiResponse<VoteService.VoteState> submit(@PathVariable String code, HttpServletRequest request) {
        return ApiResponse.of(votes.submit(code, sessions.current(request)));
    }

    @DeleteMapping("/vote-submission")
    ApiResponse<VoteService.VoteState> withdraw(@PathVariable String code, HttpServletRequest request) {
        return ApiResponse.of(votes.withdraw(code, sessions.current(request)));
    }

    @GetMapping("/match")
    ApiResponse<VoteService.MatchDto> match(@PathVariable String code, HttpServletRequest request) {
        return ApiResponse.of(votes.match(code, sessions.current(request)));
    }

    public record VoteRequest(
            @JsonAlias("preference") @NotNull VotePreference value
    ) {}
}
