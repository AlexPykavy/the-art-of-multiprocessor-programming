import java.util.concurrent.atomic.AtomicInteger;
import java.util.Queue;
import java.util.LinkedList;
import java.util.concurrent.ConcurrentLinkedQueue;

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

class QueueNConsensus implements Consensus<Integer> {
    // private final Queue<Integer> queue = new LinkedList<>();
    private final Queue<Integer> queue = new ConcurrentLinkedQueue<>();

    public Integer decide(Integer value) {
        this.queue.add(value);
        return this.queue.peek();
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 20;

        Consensus<Integer> consensus = new QueueNConsensus();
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
