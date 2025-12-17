package com.example.poketeambuilder.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.Delete
import androidx.room.OnConflictStrategy
import com.example.poketeambuilder.data.model.PokemonTeam

@Dao
interface TeamDao {
    @Query("SELECT * FROM equipos")
    suspend fun getAllTeams(): List<PokemonTeam> // toma 0 argumentos

    @Query("SELECT * FROM equipos WHERE id = :id")
    suspend fun getTeamById(id: Int): PokemonTeam?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(team: PokemonTeam)

    @Delete
    suspend fun delete(team: PokemonTeam)
}