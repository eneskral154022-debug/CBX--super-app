
package com.cbx.superapp

import android.content.Context
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

class CbxWebRtc(
    context: Context,
    private val onIceCandidate: (IceCandidate) -> Unit,
    private val onConnectionState: (PeerConnection.PeerConnectionState) -> Unit
) {
    private val audioModule: JavaAudioDeviceModule
    private val factory: PeerConnectionFactory
    private val audioSource: AudioSource
    private val audioTrack: AudioTrack

    private var peerConnection: PeerConnection? = null
    private var closed = false
    private var remoteDescriptionSet = false
    private val pendingIceCandidates = mutableListOf<IceCandidate>()

    init {
        synchronized(CbxWebRtc::class.java) {
            if (!initialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions
                        .builder(context.applicationContext)
                        .createInitializationOptions()
                )
                initialized = true
            }
        }

        audioModule = JavaAudioDeviceModule.builder(
            context.applicationContext
        ).createAudioDeviceModule()

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .createPeerConnectionFactory()

        audioSource = factory.createAudioSource(MediaConstraints())
        audioTrack = factory.createAudioTrack("CBX_AUDIO", audioSource)
        audioTrack.setEnabled(true)
    }

    fun createPeer(): Boolean {
        if (closed) return false

        val iceServers = listOf(
            PeerConnection.IceServer.builder(
                "stun:stun.l.google.com:19302"
            ).createIceServer()
        )

        val config = PeerConnection.RTCConfiguration(iceServers)

        peerConnection = factory.createPeerConnection(
            config,
            object : PeerConnection.Observer {

                override fun onIceCandidate(candidate: IceCandidate) {
                    onIceCandidate(candidate)
                }

                override fun onConnectionChange(
                    state: PeerConnection.PeerConnectionState
                ) {
                    onConnectionState(state)
                }

                override fun onSignalingChange(
                    state: PeerConnection.SignalingState
                ) {}

                override fun onIceConnectionChange(
                    state: PeerConnection.IceConnectionState
                ) {}

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}

                override fun onIceGatheringChange(
                    state: PeerConnection.IceGatheringState
                ) {}

                override fun onIceCandidatesRemoved(
                    candidates: Array<out IceCandidate>
                ) {}

                override fun onAddStream(stream: org.webrtc.MediaStream) {}

                override fun onRemoveStream(stream: org.webrtc.MediaStream) {}

                override fun onDataChannel(channel: org.webrtc.DataChannel) {}

                override fun onRenegotiationNeeded() {}

                override fun onAddTrack(
                    receiver: RtpReceiver,
                    mediaStreams: Array<out org.webrtc.MediaStream>
                ) {}

                override fun onTrack(transceiver: org.webrtc.RtpTransceiver) {}
            }
        ) ?: return false

        peerConnection?.addTrack(audioTrack, listOf("CBX_AUDIO_STREAM"))
        return true
    }

    fun createOffer(callback: (SessionDescription?) -> Unit) {
        val constraints = MediaConstraints()

        peerConnection?.createOffer(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription) {
                    peerConnection?.setLocalDescription(
                        object : SdpObserver {
                            override fun onSetSuccess() {
                                callback(description)
                            }

                            override fun onSetFailure(error: String) {
                                callback(null)
                            }

                            override fun onCreateSuccess(sdp: SessionDescription) {}
                            override fun onCreateFailure(error: String) {}
                        },
                        description
                    )
                }

                override fun onCreateFailure(error: String) {
                    callback(null)
                }

                override fun onSetSuccess() {}
                override fun onSetFailure(error: String) {}
            },
            constraints
        ) ?: callback(null)
    }

    fun createAnswer(callback: (SessionDescription?) -> Unit) {
        peerConnection?.createAnswer(
            object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription) {
                    peerConnection?.setLocalDescription(
                        object : SdpObserver {
                            override fun onSetSuccess() {
                                callback(description)
                            }

                            override fun onSetFailure(error: String) {
                                callback(null)
                            }

                            override fun onCreateSuccess(sdp: SessionDescription) {}
                            override fun onCreateFailure(error: String) {}
                        },
                        description
                    )
                }

                override fun onCreateFailure(error: String) {
                    callback(null)
                }

                override fun onSetSuccess() {}
                override fun onSetFailure(error: String) {}
            },
            MediaConstraints()
        ) ?: callback(null)
    }

    fun setRemoteDescription(
        description: SessionDescription,
        callback: (Boolean) -> Unit = {}
    ) {
        peerConnection?.setRemoteDescription(
            object : SdpObserver {
                override fun onSetSuccess() {
                    remoteDescriptionSet = true
                    val pending = synchronized(pendingIceCandidates) {
                        pendingIceCandidates.toList().also {
                            pendingIceCandidates.clear()
                        }
                    }
                    pending.forEach { peerConnection?.addIceCandidate(it) }
                    callback(true)
                }

                override fun onSetFailure(error: String) {
                    callback(false)
                }

                override fun onCreateSuccess(sdp: SessionDescription) {}
                override fun onCreateFailure(error: String) {}
            },
            description
        ) ?: callback(false)
    }

    fun addIceCandidate(candidate: IceCandidate) {
        if (remoteDescriptionSet) {
            peerConnection?.addIceCandidate(candidate)
        } else {
            synchronized(pendingIceCandidates) {
                pendingIceCandidates.add(candidate)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        audioTrack.setEnabled(!muted)
    }

    fun close() {
        if (closed) return
        closed = true

        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null

        audioTrack.dispose()
        audioSource.dispose()
        factory.dispose()
        audioModule.release()
    }

    companion object {
        @Volatile
        private var initialized = false
    }
}
