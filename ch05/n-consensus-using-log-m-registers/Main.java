import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Random;
import java.util.Stack;

class ThreadID {
    private static final AtomicInteger nextId = new AtomicInteger(0);
    private static final ThreadLocal<Integer> threadId = 
        ThreadLocal.withInitial(() -> nextId.getAndIncrement());

    public static int get() {
        return threadId.get();
    }
}

interface Consensus<T> {
    T decide(T value);
}

class TrinaryRegister {
    private final AtomicReference<Boolean> value = new AtomicReference<>(null);

    public Boolean get() {
        return this.value.get();
    }

    public boolean compareAndSet(Boolean expected, Boolean value) {
        return this.value.compareAndSet(expected, value);
    }
}

class ConsensusNode {
    final TrinaryRegister register = new TrinaryRegister();
    volatile int candidate;
    volatile int prefix;
}

class NConsensus implements Consensus<Integer> {
    public static final int LOG_M = 64;
    private final ConsensusNode[] bits = new ConsensusNode[LOG_M];

    NConsensus() {
        for (int i = 0; i < LOG_M; i++) {
            this.bits[i] = new ConsensusNode();
        }
    }

    public Integer decide(Integer value) {
        int prefix = 0;
        for (int i = 0; i < LOG_M; i++) {
            if (i > 0 && (value & (1 << (i + 1) - 1)) != prefix) {
                value = this.bits[i-1].candidate;
            }

            if (this.bits[i].register.compareAndSet(null, (value & (1 << i)) > 0)) {
                this.bits[i].candidate = value;
            }

            if (this.bits[i].register.get()) {
                prefix |= (1 << i);
            }

            this.bits[i].prefix = prefix;
        }

        return prefix;
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 100;

        Random rnd = new Random();
        NConsensus consensus = new NConsensus();
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                int proposed = rnd.nextInt(100);
                System.out.printf("Thread[%d]: decide(%d) = %d\n", threadNum, proposed, consensus.decide(proposed));
            });
            threads[i].start();
        }

        for (int i = 0; i < n; i++) {
            try {
                threads[i].join();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
    }
}
