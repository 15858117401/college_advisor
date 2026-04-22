package com.college_advisor.service.graph.state;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * React 路径专用上下文，存在 MainState 的 base channel 里。
 * 每次出错重试会新开一个 ReactRound，历史 round 保留供 debug。
 */
public record ReactContext(
    List<ReactRound> rounds
) implements Serializable {

    /** 供 Channels.base() 使用的无参构造器 */
    public ReactContext() {
        this(new ArrayList<>());
    }

    /** 当前 active / 最新的 round，没有则返回 null */
    public ReactRound currentRound() {
        if (rounds.isEmpty()) return null;
        return rounds.get(rounds.size() - 1);
    }

    /** 跨所有 rounds 的总 tool call 次数（用于安全上限检查） */
    public int totalToolCalls() {
        return rounds.stream().mapToInt(ReactRound::toolCallCount).sum();
    }

    /** 替换最后一个 round（用于更新 status / 追加消息） */
    public ReactContext updateCurrentRound(ReactRound updated) {
        if (rounds.isEmpty()) throw new IllegalStateException("No rounds to update");
        List<ReactRound> newRounds = new ArrayList<>(rounds);
        newRounds.set(newRounds.size() - 1, updated);
        return new ReactContext(newRounds);
    }

    /** 追加一个新 round */
    public ReactContext addRound(ReactRound round) {
        List<ReactRound> newRounds = new ArrayList<>(rounds);
        newRounds.add(round);
        return new ReactContext(newRounds);
    }
}
