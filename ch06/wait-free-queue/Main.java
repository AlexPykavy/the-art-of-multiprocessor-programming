import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.LinkedList;
import java.util.Stack;
import java.util.Queue;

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
    private final AtomicReferenceArray<T> proposed = new AtomicReferenceArray<>(2);

    StackBinaryConsensus() {
        this.stack.push(LOSE);
        this.stack.push(WIN);
    }

    public T decide(T value) {
        int me = ThreadID.get();
        int another = 1 - me;
        this.proposed.set(me, value);

        if (this.stack.pop() == WIN) {
            return this.proposed.get(me);
        } else {
            return this.proposed.get(another);
        }
    }
}

class Node<T> {
    public static final int PUSH = 0, POP = 1;

    final Consensus<Node<T>> consensus;
    final int op;
    final T value;
    volatile int seq;
    volatile Node<T> next, queueHead;
    volatile T popResult;

    Node(int op, T value) {
        this.op = op;
        this.value = value;
        this.consensus = new StackBinaryConsensus<>();
    }

    public Node<T> decideNext(Node<T> proposed) {
        return this.consensus.decide(proposed);
    }

    public static <T> Node<T> max(AtomicReferenceArray<Node<T>> nodes) {
        Node<T> maxNode = nodes.get(0);
        for (int i = 1; i < nodes.length(); i++) {
            if (nodes.get(i) != null && nodes.get(i).seq > maxNode.seq) {
                maxNode = nodes.get(i);
            }
        }

        return maxNode;
    }
}

class WaitFreeQueue<T> {
    private final Node<T> head = new Node<>(2, null);
    private final AtomicReferenceArray<Node<T>> announce;
    private final AtomicReferenceArray<Node<T>> tail;

    public WaitFreeQueue(int n) {
        this.announce = new AtomicReferenceArray<>(n);
        this.tail = new AtomicReferenceArray<>(n);

        for (int i = 0; i < n; i++) {
            this.tail.set(i, head);
        }
    }

    public void push(T value) {
        this.log(new Node<T>(Node.PUSH, value));
    }

    public T pop() {
        Node<T> node = new Node<T>(Node.POP, null);
        this.log(node);
        return node.popResult;
    }

    private void log(Node<T> node) {
        int me = ThreadID.get();
        this.announce.set(me, node);

        while (node.seq == 0) {
            Node<T> maxTail = Node.max(this.tail);
            int nextSeq = maxTail.seq + 1;
            Node<T> target = this.announce.get(nextSeq % this.announce.length());
            if (target == null || target.seq != 0) { // other is not set or already processed
                target = node;
            }

            Node<T> winner = maxTail.decideNext(target);
            maxTail.next = winner;

            switch (winner.op) {
                case Node.PUSH:
                    winner.queueHead = maxTail.queueHead == null ? winner : maxTail.queueHead;
                    break;
                case Node.POP:
                    if (maxTail.queueHead == null) {
                        break;
                    }

                    winner.popResult = maxTail.queueHead.value;
                    Node<T> cur = maxTail.queueHead.next;
                    while (cur != winner && cur.op != Node.PUSH) {
                        cur = cur.next;
                    }

                    winner.queueHead = (cur.op == Node.PUSH) ? cur : null;
                    break;
            }

            
            winner.seq = nextSeq;
            this.tail.set(me, winner);
        }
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