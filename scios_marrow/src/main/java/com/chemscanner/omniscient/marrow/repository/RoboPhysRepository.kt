package com.chemscanner.omniscient.marrow.repository

import javax.inject.Inject
import javax.inject.Singleton

/**
 * ROBOPHYS REPOSITORY v3.0 — Real Newtonian Robotics Engineering Specs.
 */
@Singleton
class RoboPhysRepository @Inject constructor() {

    data class RobotComponent(
        val id: String,
        val name: String,
        val type: ComponentType,
        val mass: Float,             // kg
        val friction: Float,         // rolling/static resistance coefficient
        val torque: Float? = null,   // N·m for motors/actuators
        val wheelRadiusM: Float = 0.06f // effective radius in meters
    )

    enum class ComponentType {
        MOTOR, WHEEL, SENSOR, CHASSIS, ARM
    }

    data class RoboChallenge(
        val id: String,
        val title: String,
        val objective: String,
        val targetEfficiency: Float,
        val physicsConstraints: List<String>,
        val gravityMs2: Float = 9.81f,
        val surfaceMu: Float = 0.12f
    )

    fun getComponents(): List<RobotComponent> {
        return listOf(
            RobotComponent("carbon_chassis", "Șasiu Carbon", ComponentType.CHASSIS, 1.1f, 0.05f),
            RobotComponent("titanium_chassis", "Șasiu Titan", ComponentType.CHASSIS, 2.4f, 0.05f),
            RobotComponent("brushless_motor", "Motor BLDC 24V", ComponentType.MOTOR, 0.35f, 0.02f, torque = 4.5f),
            RobotComponent("servo_high_torque", "Servo Cuplu Mare", ComponentType.MOTOR, 0.50f, 0.03f, torque = 12.0f),
            RobotComponent("traction_wheel", "Roată Tracțiune Ø12cm", ComponentType.WHEEL, 0.18f, 0.08f, wheelRadiusM = 0.06f),
            RobotComponent("omni_wheel", "Roată Omni Ø10cm", ComponentType.WHEEL, 0.14f, 0.11f, wheelRadiusM = 0.05f),
            RobotComponent("lidar_360", "LiDAR 2D 360°", ComponentType.SENSOR, 0.22f, 0.01f),
            RobotComponent("ultrasonic_sensor", "Senzor Ultrasonic", ComponentType.SENSOR, 0.05f, 0.01f),
            RobotComponent("robotic_arm", "Braț Robotic 4-DOF", ComponentType.ARM, 0.85f, 0.02f, torque = 3.0f)
        )
    }

    fun getChallenges(): List<RoboChallenge> {
        return listOf(
            RoboChallenge(
                id = "earth_obstacle",
                title = "Teren Pământ (1.0 g)",
                objective = "Proiectează un rover stabil capabil să accelereze peste 2.5 m/s² pe suprafață terestră.",
                targetEfficiency = 0.85f,
                physicsConstraints = listOf("Gravitație: 9.81 m/s²", "Rezistență rulare μ: 0.12"),
                gravityMs2 = 9.81f,
                surfaceMu = 0.12f
            ),
            RoboChallenge(
                id = "mars_sprint",
                title = "Rover Marte (0.38 g)",
                objective = "Optimizează raportul cuplu/masă pe regolit marțian cu gravitație redusă (3.71 m/s²).",
                targetEfficiency = 0.90f,
                physicsConstraints = listOf("Gravitație: 3.71 m/s²", "Regolit μ: 0.18"),
                gravityMs2 = 3.71f,
                surfaceMu = 0.18f
            ),
            RoboChallenge(
                id = "lunar_heavy",
                title = "Transport Lunar (0.165 g)",
                objective = "Configurație cu braț robotic și senzor LiDAR pentru sarcină utilă pe Lună (1.62 m/s²).",
                targetEfficiency = 0.88f,
                physicsConstraints = listOf("Gravitație: 1.62 m/s²", "Praf lunar μ: 0.22"),
                gravityMs2 = 1.62f,
                surfaceMu = 0.22f
            )
        )
    }
}
