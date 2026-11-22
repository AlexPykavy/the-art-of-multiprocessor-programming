package main

import (
	"context"
	"fmt"
	"os"
	"os/signal"
	"sync"
	"sync/atomic"
	"syscall"
)

func philosopher(ctx context.Context, wg *sync.WaitGroup, i int, chopsticks []atomic.Bool) {
	defer wg.Done()

	left, right := i, (i+1)%len(chopsticks)

	for {
		select {
		case <-ctx.Done():
			fmt.Printf("Philosopher %d is finishing...\n", i)

			return
		default:
			if !chopsticks[left].CompareAndSwap(false, true) {
				continue
			}

			if !chopsticks[right].CompareAndSwap(false, true) {
				chopsticks[left].Store(false)

				continue
			}

			fmt.Printf("Philosopher %d is feasting...\n", i)

			chopsticks[left].Store(false)
			chopsticks[right].Store(false)
		}
	}
}

func main() {
	const n int = 5
	chopsticks := make([]atomic.Bool, n)

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()

	var wg sync.WaitGroup
	wg.Add(n)

	for i := range n {
		go philosopher(ctx, &wg, i, chopsticks)
	}

	wg.Wait()

	fmt.Printf("Program finished\n")
}
