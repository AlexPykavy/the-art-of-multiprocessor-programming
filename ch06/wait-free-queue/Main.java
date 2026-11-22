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

class StackBinaryConsensus<T> implements Consensus<T> {
    public static final int WIN = 0, LOSE = 1;
    private final Stack<Integer> stack = new Stack<>();
    @SuppressWarnings("unchecked")
    private final T[] proposed = (T[]) new Object[2];

    StackBinaryConsensus() {
        this.stack.push(LOSE);
        this.stack.push(WIN);
    }

    public T decide(T value) {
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

class Node<T> {
    final Consensus<Node<T>> consensus;
    final T value;
    volatile int seq;
    volatile Node next;

    Node(T value) {
        this.value = value;
        this.consensus = new StackBinaryConsensus<>();
    }

    public Node<T> decideNext(Node<T> proposed) {
        return this.consensus.decide(proposed);
    }

    public static <T> Node<T> max(Node<T>[] nodes) {
        Node<T> maxNode = nodes[0];
        for (int i = 1; i < nodes.length; i++) {
            if (nodes[i] != null && nodes[i].seq > maxNode.seq) {
                maxNode = nodes[i];
            }
        }

        return maxNode;
    }
}

class WaitFreeQueue<T> {
    private final Node<T> sentinel = new Node(null);
    private final Node<T>[] announce;
    private final Node<T>[] tail;
    private final AtomicInteger popped = new AtomicInteger(0);

    @SuppressWarnings("unchecked")
    public WaitFreeQueue(int n) {
        this.announce = (Node<T>[]) new Node[n];
        this.tail = (Node<T>[]) new Node[n];

        for (int i = 0; i < n; i++) {
            this.tail[i] = sentinel;
        }
    }

    public void push(T value) {
        int me = ThreadID.get();
        this.announce[me] = new Node<T>(value);

        while (this.announce[me].seq == 0) {
            int cur = me;
            Node<T> maxTail = Node.max(this.tail);
            int nextSeq = maxTail.seq + 1;
            if (this.announce[nextSeq % this.announce.length] != null && this.announce[nextSeq % this.announce.length].seq == 0) { // process others
                cur = nextSeq % this.announce.length;
            }

            Node<T> target = this.announce[cur];
            Node<T> winner = maxTail.decideNext(target);
            winner.next = maxTail;
            winner.seq = nextSeq;

            this.tail[me] = winner;
        }
    }

    public T pop() {
        int headSeq = this.popped.incrementAndGet();
        for (Node<T> cur = Node.max(this.tail); cur != sentinel; cur = cur.next) {
            if (cur.seq == headSeq) {
                // cur.next = null; // help GC

                return cur.value;
            }
        }

        return null;
    }
}

public class Main {
    public static void main(String[] args) {
        int n = 2;

        WaitFreeQueue<Integer> queue = new WaitFreeQueue<>(n);
        Thread[] threads = new Thread[n];
        for (int i = 0; i < n; i++) {
            final int threadNum = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < 10; j++) {
                    int value = threadNum % 2 == 0 ? j : -j;
                    queue.push(value);
                    System.out.printf("Thread %d has pushed value: %d\n", threadNum, value);
                }

                for (int j = 0; j < 10; j++) {
                    System.out.printf("Thread %d popped value: %d\n", threadNum, queue.pop());
                }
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