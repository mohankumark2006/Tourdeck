package app.tourdeck.aap.protocol.messages

import app.tourdeck.aap.AapMessage
import app.tourdeck.aap.protocol.Channel
import app.tourdeck.aap.protocol.proto.Sensors
import com.google.protobuf.Message

open class SensorEvent(val sensorType: Int, proto: Message)
    : AapMessage(Channel.ID_SEN, Sensors.SensorsMsgType.SENSOR_EVENT_VALUE, proto)
