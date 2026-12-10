package hu.receptesch

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class RecepteschApplication

fun main(args: Array<String>) {
    runApplication<RecepteschApplication>(*args)
}
