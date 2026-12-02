package com.example.vetpoint.data.local.dao

import androidx.room.*
import com.example.vetpoint.data.local.PetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PetDao {

    @Query("SELECT * FROM pets WHERE ownerUid = :ownerUid")
    fun getPetsByOwner(ownerUid: String): Flow<List<PetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPets(pets: List<PetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPet(pet: PetEntity)

    @Query("DELETE FROM pets WHERE id = :petId")
    suspend fun deletePetById(petId: String)

    @Query("DELETE FROM pets WHERE ownerUid = :ownerUid")
    suspend fun deletePetsByOwner(ownerUid: String)

    @Delete
    suspend fun deletePet(pet: PetEntity)
}