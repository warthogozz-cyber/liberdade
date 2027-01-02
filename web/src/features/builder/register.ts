import { registerModule } from '@/shared/modules'

// Only the presence of the module enters the first load; its screens and messages load on demand.
registerModule({ key: 'builder', available: true })
