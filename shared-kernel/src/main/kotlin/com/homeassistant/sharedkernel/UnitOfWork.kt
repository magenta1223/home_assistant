package com.homeassistant.sharedkernel

/** Runs the reads and writes of one use case as a single atomic unit: all of its writes commit together, or none does. */
interface UnitOfWork {
    /** Runs [work] in one transaction and returns its result; an exception thrown by [work] rolls back every write in it. */
    fun <T> execute(work: () -> T): T
}
