package main

import (
	"context"
	"fmt"
	"os"
	"os/signal"
	"sync"
	"syscall"
)

func philosopher(ctx context.Context, wg *sync.WaitGroup, i int, chopsticks []sync.Mutex) {
	defer wg.Done()

	left, right := i, (i+1)%len(chopsticks)

	for {
		select {
		case <-ctx.Done():
			fmt.Printf("Philosopher %d is finishing...\n", i)

			return
		default:
			if !chopsticks[left].TryLock() {
				continue
			}

			if !chopsticks[right].TryLock() {
				chopsticks[left].Unlock()

				continue
			}

			fmt.Printf("Philosopher %d is feasting...\n", i)

			chopsticks[left].Unlock()
			chopsticks[right].Unlock()
		}
	}
}

func main() {
	const n int = 5
	chopsticks := make([]sync.Mutex, n)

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
