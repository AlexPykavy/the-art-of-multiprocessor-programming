class Bouncer {
    public static final int DOWN = 0;
    public static final int RIGHT = 1;
    public static final int STOP = 2;

    private final int id;
    private boolean goRight = false;
    private long last = -1;

    Bouncer(int id) {
        this.id = id;
    }

    int getId() {
        return this.id;
    }

    int visit() {
        long i = Thread.currentThread().getId();
        this.last = i;
        if (this.goRight) {
            return RIGHT;
        }
        this.goRight = true;
        if (this.last == i) {
            return STOP;
        }
        return DOWN;
    }
}

class ThreadID {
    private final Bouncer[][] bouncers;

    ThreadID(int n) {
        this.bouncers = new Bouncer[n][];
        for (int i = 0; i < n; i++) {
            this.bouncers[i] = new Bouncer[n-i];
        }

        int id = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j <= i; j++) {
                this.bouncers[j][i-j] = new Bouncer(id++);
            }
        }
    }

    int get() {
        int i = 0, j = 0;
        while (true) {
            int result = bouncers[i][j].visit();
            switch (result) {
                case Bouncer.RIGHT:
                    j++;
                    break;
                case Bouncer.DOWN:
                    i++;
                    break;
                case Bouncer.STOP:
                    return bouncers[i][j].getId();
            }
        }
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 10;
        ThreadID threadID = new ThreadID(n);

        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                int id = threadID.get();
                System.out.printf("Thread %d has OS ID: %d and bouncer ID: %d\n", threadNum, Thread.currentThread().getId(), id);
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
