package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Transacción por fotos: al abrir la más externa se fotografían los participantes; si el trabajo lanza, se restauran.
 * Las anidadas se unen a la externa (sin savepoints). Un solo hilo.
 */
public final class FakeTransactionRunner implements TransactionRunner {

    private final List<TxParticipant> participants = new ArrayList<>();
    private int depth;

    public FakeTransactionRunner(TxParticipant... participants) {
        this.participants.addAll(List.of(participants));
    }

    public FakeTransactionRunner register(TxParticipant participant) {
        participants.add(participant);
        return this;
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        if (depth > 0) {
            depth++;
            try {
                return work.get();
            } finally {
                depth--;
            }
        }
        Map<TxParticipant, Object> snapshots = new IdentityHashMap<>();
        participants.forEach(p -> snapshots.put(p, p.snapshot()));
        depth = 1;
        T result;
        try {
            result = work.get();
        } catch (RuntimeException | Error e) {
            snapshots.forEach(TxParticipant::restore);
            throw e;
        } finally {
            depth = 0;
        }
        participants.forEach(TxParticipant::afterCommit);
        return result;
    }

    public boolean inTransaction() {
        return depth > 0;
    }
}
