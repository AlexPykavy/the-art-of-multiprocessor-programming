import java.util.concurrent.atomic.AtomicInteger;

interface Lock {
    void lock();
    void unlock();
}

class ThreadID {
    private static final AtomicInteger nextId = new AtomicInteger(0);
    private static final ThreadLocal<Integer> threadId = 
        ThreadLocal.withInitial(() -> nextId.getAndIncrement());

    public static int get() {
        return threadId.get();
    }
}

class LExclusionFilter implements Lock {
    private volatile int[] level;
    private volatile int[] victim;
    private final int n, l;

    public LExclusionFilter(int n, int l) {
        this.n = n;
        this.l = l;
        level = new int[n];
        victim = new int[n-l+1];
        for (int i = 0; i < n; i++) {
            level[i] = 0;
        }
    }

    public void lock() {
        int me = ThreadID.get();
        for (int i = 1; i <= n-l; i++) {
            level[me] = i;
            victim[i] = me;
            while (sameOrHigher(me, i) && victim[i] == me) {
                // spin wait
            }
        }
    }

    public void unlock() {
        int me = ThreadID.get();
        level[me] = 0;
    }

    private boolean sameOrHigher(int me, int i) {
        for (int k = 0; k < n; k++) {
            if (k != me && level[k] >= i) {
                return true;
            }
        }
        return false;
    }
} 

public class Main {
    public static void main(String[] args) {
        int n = 4; 
        int l = 2; 
        LExclusionFilter lock = new LExclusionFilter(n, l);

        Runnable task = () -> {
            lock.lock();
            System.out.printf("Thread %d is in the critical section.\n", ThreadID.get());
            lock.unlock();
        };

        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            threads[i] = new Thread(task);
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
