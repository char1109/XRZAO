package com.chaer.rumeng.data

import com.chaer.rumeng.domain.SpaceProject

enum class GenerationPhase { QUEUED, PLANNING, IMAGES, VIDEOS, VALIDATING, READY, FAILED, CANCELLED }
data class GenerationTicket(val jobId:String,val projectId:String,val sourceRevision:Long)
data class GenerationStatus(val ticket:GenerationTicket,val phase:GenerationPhase,val message:String,val result:SpaceProject?=null)
/** Implement with authenticated PHP endpoints. Never embed provider keys in APK. */
interface SpaceGenerationGateway {
 suspend fun submit(idea:String,project:SpaceProject,idempotencyKey:String):GenerationTicket
 suspend fun status(ticket:GenerationTicket):GenerationStatus
 suspend fun cancel(ticket:GenerationTicket)
}
