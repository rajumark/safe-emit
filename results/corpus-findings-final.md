### touchlab_KaMPKit — shared/src/commonMain/kotlin/co/touchlab/kampkit/models/BreedViewModel.kt:37 [FLOW_EMIT_AFTER_CAUGHT_EMISSION]
Flow exception transparency is violated: the 'catch (Exception)' clause of this try emits again. If a downstream collector throws, the later emission throws IllegalStateException("Flow exception transparency is violated"). Use the catch operator instead.
```kotlin
    29          log.v("Clearing BreedViewModel")
    30      }
    31  
    32      private suspend fun observeBreeds() {
    33          // Refresh breeds, and emit any exception that was thrown so we can handle it downstream
    34          val refreshFlow = flow<Throwable?> {
    35              try {
    36                  breedRepository.refreshBreedsIfStale()
>   37                  emit(null)
    38              } catch (exception: Exception) {
    39                  emit(exception)
    40              }
```

