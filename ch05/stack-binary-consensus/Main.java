import java.util.concurrent.atomic.AtomicInteger;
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

class StackBinaryConsensus implements Consensus<Integer> {
    public static final int WIN = 0, LOSE = 1;
    private final Stack<Integer> stack = new Stack<>();
    private final int[] proposed = new int[2];

    StackBinaryConsensus() {
        this.stack.push(LOSE);
        this.stack.push(WIN);
    }

    public Integer decide(Integer value) {
        int me = ThreadID.get();
        int another = 1 - me;
        this.proposed[me] = value;

        if (this.stack.pop() == WIN) {
            return this.proposed[me];
        } else {
            return this.proposed[another];
        }
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 2;

        Consensus<Integer> consensus = new StackBinaryConsensus();
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                System.out.printf("Thread %d has decided value: %d\n", threadNum, consensus.decide(threadNum));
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
